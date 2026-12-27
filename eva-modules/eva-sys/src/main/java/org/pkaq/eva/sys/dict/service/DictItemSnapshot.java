package org.pkaq.eva.sys.dict.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchemaResolver;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.dict.entity.DictEntity;
import org.pkaq.eva.sys.dict.entity.DictItemEntity;
import org.pkaq.eva.sys.dict.mapper.DictMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 仅供字典写前完整性校验，不作为用户可见的明细读取入口。
 * @author PKAQ
 * @date 2026-10-31
 */
@Component
@RequiredArgsConstructor
class DictItemSnapshot {
    // 读取字典主记录的数据访问接口
    private final DictMapper mapper;

    // 字典数据源校验所用的数据库查询模板
    private final JdbcTemplate jdbc;

    // EVA 应用配置
    private final EvaConfig config;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor core;

    // 可信租户模式解析器
    private final TenantSchemaResolver resolver;

    /**
     * 每次入口先按原数据权限锁定可操作主项，仅取其不受owner裁剪的保护行。
     * 核对主项、身份及来源后返回对应编码映射。
     */
    Snapshot load(Long mainId) {
        CurrentUser user = UserContext.currentOrNull();

        // 加载明细快照前核实主项、用户和事务上下文
        if (mainId == null || mainId <= 0L || user == null || user.getUserId() <= 0L
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || jdbc.getDataSource() == null
                || !(TransactionSynchronizationManager.getResource(jdbc.getDataSource())
                instanceof ConnectionHolder holder)
                || holder.getConnection() == null) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        String schema;

        // 单体零租户直接使用配置的业务库
        if (config.isStandaloneMode() && !config.getTenant().isEnable() && user.getTenantId() == 0L) {
            schema = config.getTenant().getStandaloneSchema();
        }
        // 分库部署从核心库确认目标字典所在的租户库
        else if ((config.isSaasMode() || config.isPlatformMode()) && config.getTenant().isSchemaMode()
                && user.getTenantId() > 0L && Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())) {
            schema = core.execute(template -> {
                requireSource(config.getTenant().getCoreSchema(), "sys_tenant");
                return resolver.resolve(user.getTenantId());
            });

            // 明细快照的目标库必须与当前路由一致
            if (schema == null || !schema.equals(TenantContext.schemaName())) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        } else {
            CommonCodes.PERMISSION_DENY.newException();
            return null;
        }

        // 单体快照拒绝带入其他租户或库的上下文
        if ((TenantContext.tenantId() != null || TenantContext.schemaName() != null)
                && (!Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())
                || !schema.equals(TenantContext.schemaName()))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        requireSource(schema, "sys_dict", "sys_dict_item");
        List<DictEntity> visible = mapper.selectVisible(schema, Wrappers.<DictEntity>lambdaQuery()
                .eq(DictEntity::getId, mainId).eq(DictEntity::getDeleted, 0)
                .eq(DictEntity::getCategory, DictBusinessAccess.BUSINESS).last("FOR UPDATE"));
        DictEntity main = visible.isEmpty() ? null : visible.getFirst();

        // 字典主项不存在时禁止操作明细
        if (main == null) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }

        // 只读字典下的明细不可修改
        if (main.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
        List<DictItemEntity> items = jdbc.query("""
                SELECT ID, MAIN_ID, D_CODE, D_VALUE, SORT, FROZEN, REMARK
                FROM SYS_DICT_ITEM WHERE MAIN_ID = ? AND DELETED = 0 AND FROZEN = 9999 ORDER BY ID FOR UPDATE
                """, (row, index) -> {
                    DictItemEntity item = new DictItemEntity();
                    item.setId(row.getLong("ID"));
                    item.setMainId(row.getLong("MAIN_ID"));
                    item.setDCode(row.getString("D_CODE"));
                    item.setDValue(row.getString("D_VALUE"));
                    item.setSort(row.getDouble("SORT"));
                    Number frozen = (Number) row.getObject("FROZEN");
                    item.setFrozen(frozen == null ? null : Arrays.stream(FrozenEnumm.values())
                            .filter(value -> value.getCode() == frozen.intValue()).findFirst().orElseThrow());
                    item.setRemark(row.getString("REMARK"));
                    return item;
                }, mainId);
        return new Snapshot(main, items);
    }

    /**
     * 验证明细读取位置。
     * 确保必需的表存在于可信模式内。
     */
    private void requireSource(String schema, String... tables) {
        // 快照来源必须是合法的数据库命名空间
        if (schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 逐表核验字典操作涉及的物理来源
        for (String table : tables) {
            Map<String, Object> source = jdbc.queryForMap("""
                    SELECT pg_catalog.current_schema() AS current_schema_name,
                        (SELECT n.nspname FROM pg_catalog.pg_class c
                         JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
                         WHERE c.oid=pg_catalog.to_regclass(?)) AS relation_schema_name
                    """, table);

            // 防止字典主表或明细表回退到其他库
            if (!schema.equals(source.get("current_schema_name"))
                    || !schema.equals(source.get("relation_schema_name"))) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        }
    }

    /**
     * 保存同一次读取获得的字典主记录和明细，供写入前一致性校验。
     */
    record Snapshot(
            // 字典主记录快照
            DictEntity main,
            // 字典明细快照
            List<DictItemEntity> items) {
    }
}

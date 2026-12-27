package org.pkaq.eva.auth.adapter.audit.service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.mybatis.log.LoginLogQueryScope;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 登录日志独立事务及唯一物理来源；提交异常由调用方在代理外捕获。
 * @author PKAQ
 * @date 2026-10-30
 */
@Service
@RequiredArgsConstructor
public class LoginLogStorage {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreSchemaExecutor;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    /**
     * 一个审计动作使用独立短事务，不污染调用者事务。
     * 切换到指定存储范围后独立执行，避免业务事务影响审计。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void write(Runnable action) {
        inSource(() -> {
            LoginLogQueryScope.write(action);
            return null;
        });
    }

    /**
     * 资格与历史读取在独立只读事务内使用同一来源。
     * 通过只读事务查询集中日志或单体数据，操作结束后恢复上下文。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, rollbackFor = Exception.class)
    public <T> T read(Supplier<T> action) {
        return inSource(action);
    }

    /**
     * 拒绝临时表、缺表及 search_path 回退到其它 schema。
     * 校验实际关系归属，阻止缺表时意外回退到其他模式。
     */
    public void requireRelations(String schema, String... relations) {
        // 仅在有效事务和合法数据库命名空间内检查日志表
        if (schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")
                || !TransactionSynchronizationManager.isActualTransactionActive()) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        Set<String> found = new HashSet<>();

        // 逐表核对登录审计所依赖的物理来源
        for (String relation : relations) {
            Map<String, Object> source = jdbcTemplate.queryForMap("""
                    SELECT pg_catalog.current_schema() AS current_schema_name,
                        (SELECT n.nspname FROM pg_catalog.pg_class c
                         JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                         WHERE c.oid = pg_catalog.to_regclass(?)) AS relation_schema_name
                    """, relation);

            // 阻止搜索路径回退到其他命名空间的同名表
            if (!schema.equals(source.get("current_schema_name"))
                    || !schema.equals(source.get("relation_schema_name")) || !found.add(relation)) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        }
    }

    /**
     * 选择登录日志存储位置。
     * 根据部署模式切换到核心或单体模式，在限定事务中执行操作。
     */
    private <T> T inSource(Supplier<T> action) {
        boolean schemaMode = evaConfig.getTenant().isSchemaMode();

        // 拒绝部署模式与租户隔离配置不一致的日志访问
        if (!schemaMode && !evaConfig.isStandaloneMode()
                || schemaMode && !evaConfig.isPlatformMode() && !evaConfig.isSaasMode()) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        String schema = schemaMode ? evaConfig.getTenant().getCoreSchema()
                : evaConfig.getTenant().getStandaloneSchema();
        Supplier<T> operation = () -> {
            requireRelations(schema, "sys_login_log");
            Long previousTenant = TenantContext.tenantId();
            String previousSchema = TenantContext.schemaName();
            TenantContext.bind(0L, schema);
            try {
                return action.get();
            } finally {
                // 进入前没有租户上下文，离开时清空临时路由
                if (previousTenant == null && previousSchema == null) {
                    TenantContext.clear();
                } else {
                    TenantContext.bind(previousTenant, previousSchema);
                }
            }
        };
        return schemaMode ? coreSchemaExecutor.execute(jdbc -> operation.get()) : operation.get();
    }
}

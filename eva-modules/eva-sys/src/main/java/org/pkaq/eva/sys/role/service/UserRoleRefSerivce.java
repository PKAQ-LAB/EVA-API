package org.pkaq.eva.sys.role.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.tenant.TenantSchemaResolver;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.role.entity.RoleEntity;
import org.pkaq.eva.sys.role.entity.RoleUserEntity;
import org.pkaq.eva.sys.role.mapper.RoleMapper;
import org.pkaq.eva.sys.role.mapper.RoleUserMapper;
import org.pkaq.eva.sys.user.bo.UserGrantBo;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.pkaq.eva.sys.user.vo.AssignedRoleSummaryVo;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;

/**
 * 用户角色关系服务
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class UserRoleRefSerivce implements IUserRoleRefSerivce {
    /** 系统内置管理员账号编码。 */
    private static final String SYSTEM_ADMIN_CODE = "9999";

    /** 详情及数据权限子查询涉及的固定表，全部必须来自同一可信schema。 */
    private static final Set<String> DETAIL_TABLES = Set.of("sys_account", "sys_account_profile",
            "sys_roleuser_ref", "sys_role", "sys_organization", "sys_postuser_ref");

    // 角色与用户关联数据访问接口
    private final RoleUserMapper roleUserMapper;

    // 角色数据访问接口
    private final RoleMapper roleMapper;

    // 用户账号及档案数据访问接口
    private final UserMapper userMapper;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 可信租户与数据库模式映射解析器
    private final TenantSchemaResolver tenantSchemaResolver;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreSchemaExecutor;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 在调用方详情事务中读取可见账号及同一次已授关系快照。
     * 按当前资料来源查询真实关联，供用户详情展示。
     * @param userId 被查看账号ID
     * @return 原关系和当前操作者可读的最小角色摘要
     */
    @Transactional(readOnly = true, propagation = Propagation.MANDATORY)
    public UserRolesDetail readUserRoles(Long userId) {
        requireDetailSource();
        UserEntity user = userId == null || userId <= 0L ? null : this.userMapper.selectById(userId);

        // 用户不存在时无法读取已分配角色
        if (user == null) {
            SysCodes.CANNOT_FIND_USER.newException();
        }
        List<Long> original = this.roleUserMapper.selectRoleIds(userId);
        Set<Long> ids = this.sanitizeIds(original);
        List<AssignedRoleSummaryVo> summaries = ids.isEmpty() ? List.of() : this.roleMapper.selectMaps(
                new LambdaQueryWrapper<RoleEntity>().select(RoleEntity::getId, RoleEntity::getName,
                        RoleEntity::getCode, RoleEntity::getFrozen).in(RoleEntity::getId, ids))
                .stream().map(role -> {
                    AssignedRoleSummaryVo summary = new AssignedRoleSummaryVo();
                    // 原实体setter会改写历史code且丢失NULL，摘要只映射数据库原四字段。
                    summary.setId(Long.valueOf(role.get("id").toString()));
                    summary.setName((String) role.get("name"));
                    summary.setCode((String) role.get("code"));
                    Integer state = role.get("frozen") == null ? null
                            : Integer.valueOf(role.get("frozen").toString());

                    // 拒绝无法识别状态的角色详情
                    if (state != null && !Set.of(0, 1, 9999).contains(state)) {
                        throw new IllegalStateException("角色状态无法识别");
                    }
                    summary.setFrozen(state);
                    return summary;
                }).toList();
        return new UserRolesDetail(user, original, summaries);
    }

    /**
     * 同一次读取的内部结果，不作为HTTP实体直接暴露。
     */
    public record UserRolesDetail(
            // 已通过访问校验的目标用户档案
            UserEntity user,
            // 关联角色 ID 集合
            List<Long> roleIds,
            // 用户已分配的角色摘要
            List<AssignedRoleSummaryVo> assignedRoles) {
    }

    /**
     * 保存用户角色关系。
     * 检查目标账号与角色是否允许分配，再同步关系。
     *
     * @param bo 用户授权参数
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void saveRoles(UserGrantBo bo) {
        // 维护角色归属必须指定目标用户
        if (bo == null || bo.getUserId() == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        Long userId = bo.getUserId();
        this.ensureUserExists(userId);

        Set<Long> incoming = this.sanitizeIds(bo.getRoleIds());
        this.ensureRolesUsable(incoming);

        Set<Long> existing = this.roleUserMapper.selectList(
                        new LambdaQueryWrapper<RoleUserEntity>()
                                .select(RoleUserEntity::getRoleId)
                                .eq(RoleUserEntity::getUserId, userId))
                .stream()
                .map(RoleUserEntity::getRoleId)
                .collect(Collectors.toSet());

        Set<Long> toInsert = new HashSet<>(incoming);
        toInsert.removeAll(existing);
        Set<Long> toDelete = new HashSet<>(existing);
        toDelete.removeAll(incoming);

        // 撤销用户不再持有的角色关系
        if (!toDelete.isEmpty()) {
            this.roleUserMapper.delete(new LambdaQueryWrapper<RoleUserEntity>()
                    .eq(RoleUserEntity::getUserId, userId)
                    .in(RoleUserEntity::getRoleId, toDelete));
        }

        // 仅为本次新增的角色建立关联
        if (!toInsert.isEmpty()) {
            // 逐项写入用户新获得的角色
            for (Long roleId : toInsert) {
                RoleUserEntity ref = new RoleUserEntity();
                ref.setRoleId(roleId);
                ref.setUserId(userId);
                this.roleUserMapper.insert(ref);
            }
        }

        // 角色归属实际变化时更新用户权限版本
        if (!toInsert.isEmpty() || !toDelete.isEmpty()) {
            this.userMapper.incrementPermVer(userId);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
        }
    }

    /**
     * 防止search_path正确但必要表从core或第三schema回退，身份和来源不随数据开关关闭。
     * 确认账号与角色关系表属于预期模式。
     */
    private void requireDetailSource() {
        CurrentUser user = UserContext.currentOrNull();

        // 读取用户角色详情必须具备有效身份和事务
        if (user == null || user.getUserId() <= 0L
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || this.jdbcTemplate.getDataSource() == null
                || !(TransactionSynchronizationManager.getResource(this.jdbcTemplate.getDataSource())
                        instanceof ConnectionHolder holder) || holder.getConnection() == null) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        String expected;

        // 单体部署使用配置的业务库核验用户角色
        if (this.evaConfig.isStandaloneMode() && !this.evaConfig.getTenant().isEnable()) {
            expected = this.evaConfig.getTenant().getStandaloneSchema();

            // 单体用户角色查询仅接受零租户身份
            if (user.getTenantId() != 0L) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        }
        // 分库部署按已认证租户确定角色详情来源
        else if ((this.evaConfig.isSaasMode() || this.evaConfig.isPlatformMode())
                && this.evaConfig.getTenant().isSchemaMode() && user.getTenantId() > 0L) {
            // 用户所属租户与当前数据库路由必须一致
            if (!Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())
                    || TenantContext.schemaName() == null) {
                CommonCodes.PERMISSION_DENY.newException();
            }
            expected = resolveDetailSchema(user.getTenantId());
        } else {
            CommonCodes.PERMISSION_DENY.newException();
            return;
        }

        // 拒绝非法库名或与预期归属不符的访问上下文
        if (expected == null || !expected.matches("[a-z_][a-z0-9_]{0,62}")
                || ((TenantContext.tenantId() != null || TenantContext.schemaName() != null)
                && (!Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())
                || !expected.equals(TenantContext.schemaName())))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        List<Map<String, Object>> sources = this.jdbcTemplate.queryForList("""
                SELECT pg_catalog.current_schema() AS current_schema_name, r.name AS relation_name,
                    n.nspname AS relation_schema_name
                FROM (VALUES (?), (?), (?), (?), (?), (?)) AS r(name)
                LEFT JOIN pg_catalog.pg_class c ON c.oid = pg_catalog.to_regclass(r.name)
                LEFT JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                """, "sys_account", "sys_account_profile", "sys_roleuser_ref", "sys_role",
                "sys_organization", "sys_postuser_ref");
        Set<String> names = new HashSet<>();

        // 逐表检查用户角色详情涉及的物理表来源
        for (Map<String, Object> source : sources) {
            // 禁止在当前租户缺表时回退到其他库
            if (!expected.equals(source.get("current_schema_name"))
                    || !expected.equals(source.get("relation_schema_name"))) {
                CommonCodes.PERMISSION_DENY.newException();
            }
            names.add((String) source.get("relation_name"));
        }

        // 所需的用户角色表必须全部存在且没有重复
        if (sources.size() != DETAIL_TABLES.size() || !names.equals(DETAIL_TABLES)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 局部复核权威映射表实际来自core，拒绝临时表或同名表遮蔽，不修改全局resolver。
     * 按当前部署和可信租户身份定位私有数据。
     */
    private String resolveDetailSchema(long tenantId) {
        String core = this.evaConfig.getTenant().getCoreSchema();

        // 读取租户归属前校验核心库名称
        if (core == null || !core.matches("[a-z_][a-z0-9_]{0,62}")) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        return this.coreSchemaExecutor.execute(template -> {
            Map<String, Object> source = template.queryForMap("""
                    SELECT pg_catalog.current_schema() AS control_schema_name,
                        (SELECT n.nspname FROM pg_catalog.pg_class c
                            JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                            WHERE c.oid = pg_catalog.to_regclass(?)) AS control_relation_schema
                    """, "sys_tenant");

            // 租户路由元数据必须来自配置的核心库
            if (!core.equals(source.get("control_schema_name"))
                    || !core.equals(source.get("control_relation_schema"))) {
                CommonCodes.PERMISSION_DENY.newException();
            }
            // 执行器在finally恢复原事务search_path，不读取core账号、关系或角色。
            return this.tenantSchemaResolver.resolve(tenantId);
        });
    }

    /**
     * 检查用户授权对象。
     * 账号不存在时拒绝继续调整角色。
     */
    private void ensureUserExists(Long userId) {
        UserEntity user = this.userMapper.selectById(userId);

        // 用户不存在时禁止分配角色
        if (user == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        // 禁止调整内置管理员或只读用户的角色
        if (user.getFrozen() == FrozenEnumm.READ_ONLY || SYSTEM_ADMIN_CODE.equals(user.getCode())) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 检查待分配角色。
     * 阻止选择不存在或不可用的角色。
     */
    private void ensureRolesUsable(Set<Long> roleIds) {
        // 未选择角色时无需核验角色可用性
        if (roleIds.isEmpty()) {
            return;
        }

        List<RoleEntity> roles = this.roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
                .select(RoleEntity::getId)
                .in(RoleEntity::getId, roleIds)
                .ne(RoleEntity::getFrozen, FrozenEnumm.FROZEN));

        // 选中角色未全部匹配时禁止保存分配
        if (roles.size() != roleIds.size()) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }
    }

    /**
     * 整理角色选择。
     * 过滤空值和重复编号，防止重复授权。
     */
    private Set<Long> sanitizeIds(List<Long> ids) {
        // 没有待处理编号时返回空集合
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptySet();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }
}

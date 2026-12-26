package org.pkaq.sys.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.mybatis.tenant.TargetTenantExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 在平台事务内维护目标租户 schema 的账号与本地授权数据。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class TenantPrivateAccountService {
    // 沿用登录校验使用的 BCrypt 格式，直接保存无算法前缀的摘要。
    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    private static final long ROOT_PID = 0L;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // 目标租户独立数据库模式执行器
    private final TargetTenantExecutor targetTenantExecutor;

    /**
     * 初始化租户根组织和管理员账号。
     * 在租户私有模式建立根组织并关联首个管理账号。
     *
     * @param tenantId 租户ID
     * @param adminId 管理员ID
     * @param tenantCode 租户编码
     * @param tenantName 租户名称
     * @param account 管理员账号
     * @param password 管理员明文密码
     */
    public void createRootOrganizationAndAdministrator(Long tenantId, Long adminId, String tenantCode,
                                                       String tenantName, String account, String password) {
        targetTenantExecutor.execute(tenantId, () -> {
            long rootOrganizationId = IdWorker.getId();
            jdbcTemplate.update("""
                    INSERT INTO SYS_ORGANIZATION(
                        ID, REVISION, DELETED, FROZEN, SORT, UTC_CREATE,
                        NAME, CODE, PID, PATH, ISLEAF)
                    VALUES (?, 0, 0, ?, 0, CURRENT_TIMESTAMP, ?, ?, ?, ?, TRUE)
                    """, rootOrganizationId, FrozenEnumm.READ_ONLY.getCode(), tenantName, tenantCode,
                    ROOT_PID, "/" + rootOrganizationId);

            jdbcTemplate.update("""
                    INSERT INTO SYS_ACCOUNT(
                        ID, REVISION, DELETED, FROZEN, SORT, UTC_CREATE,
                        ACCOUNT, PASSWORD, NICK_NAME, PERM_VER)
                    VALUES (?, 0, 0, ?, 0, CURRENT_TIMESTAMP, ?, ?, ?, 0)
                    """, adminId, FrozenEnumm.READ_ONLY.getCode(), account,
                    PASSWORD_ENCODER.encode(password), account);
            jdbcTemplate.update("""
                    INSERT INTO SYS_ACCOUNT_PROFILE(ACCOUNT_ID, CODE, NAME, DEPT_ID)
                    VALUES (?, ?, ?, ?)
                    """, adminId, account, account, rootOrganizationId);
            return null;
        });
    }

    /**
     * 查询租户管理员账号。
     * 在目标租户数据源内定位已有管理身份。
     */
    public String findAdministratorAccount(Long tenantId, Long adminId) {
        return targetTenantExecutor.execute(tenantId, () -> jdbcTemplate.query("""
                SELECT ACCOUNT FROM SYS_ACCOUNT WHERE ID = ? AND COALESCE(DELETED, 0) = 0
                """, resultSet -> resultSet.next() ? resultSet.getString(1) : null, adminId));
    }

    /**
     * 更新租户全部账号权限版本。
     * 在私有账号表递增版本并返回受影响用户集合。
     */
    public Set<Long> incrementAllPermVersions(Long tenantId) {
        return targetTenantExecutor.execute(tenantId, () -> {
            Set<Long> userIds = activeUserIds();
            jdbcTemplate.update("""
                    UPDATE SYS_ACCOUNT SET PERM_VER = COALESCE(PERM_VER, 0) + 1
                    WHERE COALESCE(DELETED, 0) = 0
                    """);
            return userIds;
        });
    }

    /**
     * 落实租户账号上限。
     * 定位超出授权人数的账号并在目标租户内限制其使用。
     */
    public Set<Long> enforceUserLimit(Long tenantId, Long adminId, int userLimit) {
        return targetTenantExecutor.execute(tenantId, () -> {
            int limit = Math.max(userLimit, 0);
            List<Long> overflow = jdbcTemplate.queryForList("""
                    SELECT ID FROM SYS_ACCOUNT
                    WHERE ID <> ? AND COALESCE(DELETED, 0) = 0 AND COALESCE(FROZEN, 0) = 0
                    ORDER BY UTC_CREATE ASC NULLS FIRST, ID ASC
                    OFFSET ?
                    """, Long.class, adminId, limit);

            // 逐个处理超过租户用户上限的账号
            for (Long userId : overflow) {
                jdbcTemplate.update("""
                        UPDATE SYS_ACCOUNT SET FROZEN = 1, PERM_VER = COALESCE(PERM_VER, 0) + 1
                        WHERE ID = ? AND COALESCE(DELETED, 0) = 0 AND COALESCE(FROZEN, 0) = 0
                        """, userId);
            }
            return new HashSet<>(overflow);
        });
    }

    /**
     * 逻辑删除租户内账号。
     * 在私有模式标记账号失效并保留受影响编号。
     */
    public Set<Long> softDeleteTenantAccounts(Long tenantId) {
        return targetTenantExecutor.execute(tenantId, () -> {
            Set<Long> userIds = activeUserIds();
            jdbcTemplate.update("DELETE FROM SYS_POSTUSER_REF");
            jdbcTemplate.update("DELETE FROM SYS_ROLEUSER_REF");
            jdbcTemplate.update("DELETE FROM SYS_ROLERES_REF");
            jdbcTemplate.update("UPDATE SYS_ROLE SET DELETED = ID WHERE COALESCE(DELETED, 0) = 0");
            jdbcTemplate.update("""
                    UPDATE SYS_ACCOUNT
                    SET DELETED = ID, PERM_VER = COALESCE(PERM_VER, 0) + 1
                    WHERE COALESCE(DELETED, 0) = 0
                    """);
            return userIds;
        });
    }

    /**
     * 收回租户内越界授权。
     * 将各角色资源与平台允许集合比较，返回被调整的角色。
     */
    public Set<Long> pruneRoleResources(Long tenantId, Set<Long> allowedResourceIds) {
        return targetTenantExecutor.execute(tenantId, () -> {
            Set<Long> roleIds = new HashSet<>(jdbcTemplate.queryForList("""
                    SELECT ID FROM SYS_ROLE WHERE COALESCE(DELETED, 0) = 0
                    """, Long.class));
            List<Long> granted = jdbcTemplate.queryForList(
                    "SELECT DISTINCT RESOURCE_ID FROM SYS_ROLERES_REF", Long.class);

            // 逐项复核租户角色已持有的资源
            for (Long resourceId : granted) {
                // 收回超出租户最新授权范围的资源关系
                if (!allowedResourceIds.contains(resourceId)) {
                    jdbcTemplate.update("DELETE FROM SYS_ROLERES_REF WHERE RESOURCE_ID = ?", resourceId);
                }
            }
            return roleIds;
        });
    }

    /**
     * 获取租户有效账号编号。
     * 切换到指定租户后查询当前仍有效的账号。
     */
    public Set<Long> listActiveUserIds(Long tenantId) {
        return targetTenantExecutor.execute(tenantId, this::activeUserIds);
    }

    /**
     * 读取本地有效账号集合。
     * 在已切换的数据源中排除删除记录并汇总编号。
     */
    private Set<Long> activeUserIds() {
        return new HashSet<>(jdbcTemplate.queryForList("""
                SELECT ID FROM SYS_ACCOUNT WHERE COALESCE(DELETED, 0) = 0
                """, Long.class));
    }
}

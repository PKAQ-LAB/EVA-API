package org.pkaq.eva.sys.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TargetTenantExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 在租户私有 schema 中维护系统管理员角色及有效资源副本。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class TenantLocalAdminService {
    private static final String ADMIN_ROLE_CODE = "TENANT_ADMIN";

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 目标租户独立数据库模式执行器
    private final TargetTenantExecutor targetTenantExecutor;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreSchemaExecutor;

    /**
     * 同步租户内部的管理员授权。
     * 进入目标租户模式维护管理角色、账号关联及有效资源。
     */
    public void synchronize(Long tenantId, Long adminId) {
        // 非分库部署无需同步租户私有管理员
        if (!evaConfig.getTenant().isSchemaMode()) {
            return;
        }
        targetTenantExecutor.execute(tenantId, () -> {
            Long roleId = jdbcTemplate.query("""
                    SELECT ID FROM SYS_ROLE
                    WHERE CODE = ? AND COALESCE(DELETED, 0) = 0
                    """, resultSet -> resultSet.next() ? resultSet.getLong(1) : null, ADMIN_ROLE_CODE);

            // 首次同步时在租户库创建管理员角色
            if (roleId == null) {
                roleId = IdWorker.getId();
                jdbcTemplate.update("""
                        INSERT INTO SYS_ROLE(ID, REVISION, DELETED, FROZEN, SORT, CODE, NAME, DATA_SCOPE)
                        VALUES (?, 0, 0, 9999, 0, ?, '租户管理员', '0000')
                        """, roleId, ADMIN_ROLE_CODE);
            }
            jdbcTemplate.update("""
                    INSERT INTO SYS_ROLEUSER_REF(ROLE_ID, USER_ID) VALUES (?, ?)
                    ON CONFLICT (ROLE_ID, USER_ID) DO NOTHING
                    """, roleId, adminId);

            List<Long> resources = coreSchemaExecutor.execute(template -> template.queryForList("""
                    SELECT RESOURCE_ID FROM SYS_TENANT_RESOURCE WHERE TENANT_ID = ?
                    """, Long.class, tenantId));
            jdbcTemplate.update("DELETE FROM SYS_ROLERES_REF WHERE ROLE_ID = ?", roleId);

            // 按平台授权逐项同步租户管理员的资源
            for (Long resourceId : resources) {
                jdbcTemplate.update("""
                        INSERT INTO SYS_ROLERES_REF(ROLE_ID, RESOURCE_ID) VALUES (?, ?)
                        ON CONFLICT (ROLE_ID, RESOURCE_ID) DO NOTHING
                        """, roleId, resourceId);
            }
            return null;
        });
    }
}

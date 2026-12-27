package org.pkaq.eva.mybatis.tenant;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.properties.TenantProperties;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 目标租户执行身份边界测试。
 *
 * @author PKAQ
 */
class TargetTenantExecutorSecurityTest {
    @Test
    void tenantRoleAdminCannotInspectAnotherTenant() {
        TargetTenantExecutor executor = new TargetTenantExecutor(platformSchemaConfig(), null);
        CurrentUser tenantAdmin = new CurrentUser()
                .setTenantId(101L)
                .setRolesMap(Map.of(1L,
                        new CurrentUser.GrantedRoles("租户管理员", AccessConstants.ADMIN_ROLE_NAME)));

        UserContext.runWith(tenantAdmin, () -> assertThrows(SecurityException.class,
                () -> executor.execute(102L, () -> "denied")));
    }

    @Test
    void rejectsInvalidTargetTenantBeforeRouting() {
        TargetTenantExecutor executor = new TargetTenantExecutor(platformSchemaConfig(), null);
        CurrentUser platformAdmin = new CurrentUser()
                .setTenantId(0L)
                .setRolesMap(Map.of(1L,
                        new CurrentUser.GrantedRoles("平台管理员", AccessConstants.ADMIN_ROLE_NAME)));

        UserContext.runWith(platformAdmin, () -> assertThrows(SecurityException.class,
                () -> executor.execute(0L, () -> "denied")));
    }

    private EvaConfig platformSchemaConfig() {
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_PLATFORM);
        TenantProperties tenant = new TenantProperties();
        tenant.setEnable(true);
        tenant.setMode(TenantProperties.MODE_SCHEMA);
        config.setTenant(tenant);
        return config;
    }
}

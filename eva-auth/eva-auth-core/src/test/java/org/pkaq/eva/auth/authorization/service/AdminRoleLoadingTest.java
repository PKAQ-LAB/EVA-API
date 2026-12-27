package org.pkaq.eva.auth.authorization.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.spi.model.RoleSnapshot;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证纯认证应用的角色加载边界。
 * 角色可按需独立查询，用户档案和数据范围仍遵循各自的开关。
 */
class AdminRoleLoadingTest {
    /**
     * 验证仅启用角色查询的管理员身份。
     * 未启用时不读表，开启后只加载角色，随后撤权或关闭认证均不得保留管理员资格。
     */
    @Test
    void loadsRolesOnlyWhenEnabled() {
        AuthConfig config = new AuthConfig();
        IPermissionSnapshotQuery roles = mock(IPermissionSnapshotQuery.class);
        IAccountProfileQuery profiles = mock(IAccountProfileQuery.class);
        var service = new AuthPermissionContextService(config, roles, mock(ITenantAuthRouter.class), profiles);
        var state = new AccountSnapshot();
        var role = new RoleSnapshot();
        role.setId(3L);
        role.setCode("ROLE_ADMIN");
        role.setDeleted(0L);
        role.setDataScope("0000");

        assertTrue(service.findRoles(7L, 0L).isEmpty());
        verifyNoInteractions(roles, profiles);
        config.getAuth().getAuthentication().setLoadRoles(true);
        when(roles.findRoles(7L)).thenReturn(List.of(role));
        var admin = service.buildUser(7L, 0L, "demo", state);
        UserContext.runWith(admin, () -> {
            assertTrue(UserContext.isAdmin());
            assertFalse(UserContext.isPlatformAdmin());
            assertTrue(admin.getDataScopes().isEmpty());
            assertTrue(admin.getCapabilities().isEmpty());
        });
        role.setDeleted(1L);
        assertTrue(service.findRoles(7L, 0L).isEmpty());
        role.setDeleted(0L);
        config.getAuth().getAuthentication().setEnabled(false);
        assertTrue(service.findRoles(7L, 0L).isEmpty());
        verifyNoInteractions(profiles);
    }
}

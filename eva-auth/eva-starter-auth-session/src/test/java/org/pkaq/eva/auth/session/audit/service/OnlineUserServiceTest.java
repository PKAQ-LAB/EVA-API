package org.pkaq.eva.auth.session.audit.service;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.session.SessionFixtures;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

class OnlineUserServiceTest {
    private SessionRecord session(String account, long tenantId, long userId) {
        return SessionFixtures.read(account, tenantId, userId, 0).session();
    }


    @Test
    void returnsResolvedAccountWithoutMistakingLegacyUserIdForAccount() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        doReturn(List.of(session("admin", 0, 11), session(null, 0, 12)))
                .when(tokenUtil).list(0L);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), mock(ILoginAudit.class));

        var sessions = service.list(null, null);

        assertEquals("admin", sessions.stream().filter(item -> item.getUserId() == 11L)
                .findFirst().orElseThrow().getAccount());
        assertNull(sessions.stream().filter(item -> item.getUserId() == 12L)
                .findFirst().orElseThrow().getAccount());
    }

    @Test
    void listsOnlyStandaloneSessionsWithoutExposingToken() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        doReturn(List.of(session("u", 0, 11), session("u2",99, 12)))
                .when(tokenUtil).list(0L);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), mock(ILoginAudit.class));

        var result = service.list(null, null);

        assertEquals(1, result.size());
        assertEquals(11L, result.getFirst().getUserId());
        assertEquals("web", result.getFirst().getDevice());
        assertEquals(200L, result.getFirst().getIssuedAt());
        assertEquals(220L, result.getFirst().getLastActiveAt());
        verify(tokenUtil).list(0L);
    }

    @Test
    void evictsTenantAwareSessionKey() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        ILoginAudit loginLogService = mock(ILoginAudit.class);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), loginLogService);

        service.offline(11L, null);

        verify(tokenUtil).removeUser(0L, 11L);
        verify(loginLogService).closeUserSessions(0L, 11L, "ADMIN_FORCED");
    }

    @Test
    void tenantUserReadsOnlyTrustedTenantPrefixAndIgnoresTargetTenant() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        doReturn(List.of(session("u", 7, 11), session("u2", 70, 12)))
                .when(tokenUtil).list(7L);
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_SAAS);
        OnlineUserService service = new OnlineUserService(tokenUtil, config, mock(ILoginAudit.class));

        final List<?>[] result = new List<?>[1];
        UserContext.runWith(new CurrentUser().setTenantId(7L),
                () -> result[0] = service.list(null, 99L));

        assertEquals(1, result[0].size());
        verify(tokenUtil).list(7L);
    }

    @Test
    void platformAdminCanReadGlobalSessionsWhileMalformedKeysAreIgnored() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        doReturn(List.of(session("u", 7, 11), session("u2", 70, 12)))
                .when(tokenUtil).list(null);
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_PLATFORM);
        OnlineUserService service = new OnlineUserService(tokenUtil, config, mock(ILoginAudit.class));
        CurrentUser admin = new CurrentUser().setApplicationMode(config.getMode()).setUserId(9L)
                .setTenantId(0L).setRolesMap(Map.of(1L,
                new CurrentUser.GrantedRoles("平台管理员", AccessConstants.ADMIN_ROLE_NAME)));

        final List<?>[] result = new List<?>[1];
        UserContext.runWith(admin, () -> result[0] = service.list(null, null));

        assertEquals(2, result[0].size());
        verify(tokenUtil).list(null);
    }

    /**
     * 限制租户管理员的会话管理范围。
     * 平台模式下即使混入系统同名角色，查询和强制下线也必须限定在当前租户。
     */
    @Test
    void tenantAdminCannotManageOtherSessions() {
        IAuthSessionStore tokenUtil = mock(IAuthSessionStore.class);
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_PLATFORM);
        OnlineUserService service = new OnlineUserService(tokenUtil, config, mock(ILoginAudit.class));
        CurrentUser admin = new CurrentUser().setApplicationMode(config.getMode()).setUserId(9L)
                .setTenantId(7L).setRolesMap(Map.of(
                        1L, new CurrentUser.GrantedRoles("仿冒角色", AccessConstants.ADMIN_ROLE_NAME),
                        2L, new CurrentUser.GrantedRoles("租户管理员", "ROLE_TENANT_ADMIN")));

        UserContext.runWith(admin, () -> {
            service.list(null, null);
            service.offline(11L, 99L);
        });

        verify(tokenUtil).list(7L);
        verify(tokenUtil).removeUser(7L, 11L);
    }
}

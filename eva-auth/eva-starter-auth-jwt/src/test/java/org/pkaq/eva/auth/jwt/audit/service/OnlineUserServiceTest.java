package org.pkaq.eva.auth.jwt.audit.service;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

class OnlineUserServiceTest {

    @Test
    void returnsResolvedAccountWithoutMistakingLegacyUserIdForAccount() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
        doReturn(Map.of("0:11:new", Map.of("loginAccount", "admin"),
                "0:12:old", Map.of("account", "12")))
                .when(tokenUtil).getTokens(0L);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), mock(ILoginAudit.class));

        var sessions = service.list(null, null);

        assertEquals("admin", sessions.stream().filter(item -> item.getUserId() == 11L)
                .findFirst().orElseThrow().getAccount());
        assertNull(sessions.stream().filter(item -> item.getUserId() == 12L)
                .findFirst().orElseThrow().getAccount());
    }

    @Test
    void listsOnlyStandaloneSessionsWithoutExposingToken() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
        doReturn(Map.of(
                "0:11:web-1", Map.of("device", "web", "token", "secret"),
                "99:12:mobile-1", Map.of("device", "mobile", "token", "other-secret")))
                .when(tokenUtil).getTokens(0L);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), mock(ILoginAudit.class));

        var result = service.list(null, null);

        assertEquals(1, result.size());
        assertEquals(11L, result.getFirst().getUserId());
        assertEquals("web", result.getFirst().getDevice());
        verify(tokenUtil).getTokens(0L);
    }

    @Test
    void evictsTenantAwareSessionKey() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
        ILoginAudit loginLogService = mock(ILoginAudit.class);
        OnlineUserService service = new OnlineUserService(tokenUtil, new EvaConfig(), loginLogService);

        service.offline(11L, null);

        verify(tokenUtil).removeToken(0L, 11L);
        verify(loginLogService).closeUserSessions(0L, 11L, "ADMIN_FORCED");
    }

    @Test
    void tenantUserReadsOnlyTrustedTenantPrefixAndIgnoresTargetTenant() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
        doReturn(Map.of(
                "7:11:web-1", Map.of("device", "web", "token", "secret"),
                "70:12:other-1", Map.of("device", "other"),
                "broken", Map.of("device", "invalid")))
                .when(tokenUtil).getTokens(7L);
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_SAAS);
        OnlineUserService service = new OnlineUserService(tokenUtil, config, mock(ILoginAudit.class));

        final List<?>[] result = new List<?>[1];
        UserContext.runWith(new CurrentUser().setTenantId(7L),
                () -> result[0] = service.list(null, 99L));

        assertEquals(1, result[0].size());
        verify(tokenUtil).getTokens(7L);
    }

    @Test
    void platformAdminCanReadGlobalSessionsWhileMalformedKeysAreIgnored() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
        doReturn(Map.of(
                "7:11:web-1", Map.of("device", "web"),
                "9:12:mobile-1", Map.of("device", "mobile"),
                "bad:key", Map.of("device", "invalid")))
                .when(tokenUtil).getTokens(null);
        EvaConfig config = new EvaConfig();
        config.setMode(AccessConstants.MODE_PLATFORM);
        OnlineUserService service = new OnlineUserService(tokenUtil, config, mock(ILoginAudit.class));
        CurrentUser admin = new CurrentUser().setApplicationMode(config.getMode()).setUserId(9L)
                .setTenantId(0L).setRolesMap(Map.of(1L,
                new CurrentUser.GrantedRoles("平台管理员", AccessConstants.ADMIN_ROLE_NAME)));

        final List<?>[] result = new List<?>[1];
        UserContext.runWith(admin, () -> result[0] = service.list(null, null));

        assertEquals(2, result[0].size());
        verify(tokenUtil).getTokens(null);
    }

    /**
     * 限制租户管理员的会话管理范围。
     * 平台模式下即使混入系统同名角色，查询和强制下线也必须限定在当前租户。
     */
    @Test
    void tenantAdminCannotManageOtherSessions() {
        CacheTokenUtil tokenUtil = mock(CacheTokenUtil.class);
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

        verify(tokenUtil).getTokens(7L);
        verify(tokenUtil).removeToken(7L, 11L);
    }
}

package org.pkaq.eva.auth.jwt.authentication.filter;

import jakarta.servlet.FilterChain;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.Auth;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.eva.auth.spi.IResourcePermissionQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.spi.model.RoleSnapshot;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * JwtAuthFilter 单元测试
 *
 * @author PKAQ
 */
@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private CacheTokenUtil cacheTokenUtil;
    @Mock
    private TokenUtils tokenUtil;
    @Mock
    private IAccountQuery authUserService;
    @Mock
    private IPermissionSnapshotQuery permissionQuery;
    @Mock
    private IAccountProfileQuery profileQuery;
    @Mock
    private IResourcePermissionQuery roleResourceCacheService;
    @Mock
    private ITenantIdentityResolver tenantLoginResolver;
    @Mock
    private ITenantAuthRouter tenantAuthRoutingService;
    @Mock
    private FilterChain filterChain;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectRequestWhenPermVerChanged() throws Exception {
        AuthConfig evaConfig = buildEvaConfig();
        JwtAuthFilter filter = new JwtAuthFilter(
                jwtUtil,
                evaConfig,
                cacheTokenUtil,
                tokenUtil,
                authUserService,
                new ResourceAuthorizationService(evaConfig, roleResourceCacheService),
                tenantLoginResolver,
                tenantAuthRoutingService,
                new AuthPermissionContextService(evaConfig, permissionQuery, tenantAuthRoutingService, profileQuery)
        , jwtAccess());

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/list");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenUtil.getToken(request)).thenReturn("mock-token");
        when(jwtUtil.getUid("mock-token")).thenReturn(1001L);
        when(jwtUtil.valid("mock-token")).thenReturn(true);
        when(jwtUtil.isAccessToken("mock-token")).thenReturn(true);
        when(jwtUtil.getSessionId("mock-token")).thenReturn("device");
        when(cacheTokenUtil.matchesChannelToken(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq(1001L),
                org.mockito.ArgumentMatchers.eq("device"), org.mockito.ArgumentMatchers.eq("web"), org.mockito.ArgumentMatchers.eq("mock-token"),
                org.mockito.ArgumentMatchers.eq(false))).thenReturn(true);
        when(jwtUtil.getAccount("mock-token")).thenReturn("admin");
        when(jwtUtil.getPermVer("mock-token")).thenReturn(1L);
        AccountSnapshot authState = new AccountSnapshot();
        authState.setFrozen(FrozenEnumm.UN_FROZEN);
        authState.setPermVer(2L);
        when(authUserService.getAccountState(1001L)).thenReturn(authState);

        filter.doFilter(request, response, filterChain);

        assertTrue(response.getContentAsString().contains("\"code\":\"0x00200-00011\""));
        assertFalse(response.getContentAsString().contains("\"success\":true"));
        verify(filterChain, never()).doFilter(request, response);
        verify(roleResourceCacheService, never())
                .hasPermission(0L, List.of(1L, 2L), "GET", "/api/user/list");
    }

    /**
     * 验证请求的管理员权限来源。
     * 同一系统角色只允许零租户账号使用，其他租户不得获得该角色的资源或数据范围。
     */
    @ParameterizedTest
    @ValueSource(longs = {0L, 8L})
    void shouldBuildThreadUserFromTrustedServerRoles(long tenantId) throws Exception {
        AuthConfig evaConfig = buildEvaConfig();
        JwtAuthFilter filter = new JwtAuthFilter(
                jwtUtil, evaConfig, cacheTokenUtil, tokenUtil, authUserService,
                new ResourceAuthorizationService(evaConfig, roleResourceCacheService),
                tenantLoginResolver, tenantAuthRoutingService,
                new AuthPermissionContextService(evaConfig, permissionQuery, tenantAuthRoutingService, profileQuery), jwtAccess());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/list");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenUtil.getToken(request)).thenReturn("mock-token");
        when(jwtUtil.getUid("mock-token")).thenReturn(1001L);
        when(jwtUtil.valid("mock-token")).thenReturn(true);
        when(jwtUtil.isAccessToken("mock-token")).thenReturn(true);
        when(jwtUtil.getSessionId("mock-token")).thenReturn("device");
        when(cacheTokenUtil.matchesChannelToken(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq(1001L),
                org.mockito.ArgumentMatchers.eq("device"), org.mockito.ArgumentMatchers.eq("web"), org.mockito.ArgumentMatchers.eq("mock-token"),
                org.mockito.ArgumentMatchers.eq(false))).thenReturn(true);
        when(jwtUtil.getAccount("mock-token")).thenReturn("admin-account");
        when(jwtUtil.getPermVer("mock-token")).thenReturn(3L);
        when(jwtUtil.getTenantId("mock-token")).thenReturn(tenantId);
        RoleSnapshot adminRole = new RoleSnapshot();
        adminRole.setId(10L);
        adminRole.setName("平台管理员");
        adminRole.setCode(AccessConstants.ADMIN_ROLE_NAME);
        AccountSnapshot authState = new AccountSnapshot();
        authState.setFrozen(FrozenEnumm.UN_FROZEN);
        authState.setPermVer(3L);
        AccountProfileSnapshot profile = new AccountProfileSnapshot();
        profile.setName("管理员");
        when(profileQuery.findProfile(1001L)).thenReturn(profile);
        evaConfig.getDataPermission().setEnable(true);
        when(permissionQuery.findRoles(1001L)).thenReturn(List.of(adminRole));
        when(authUserService.getAccountState(1001L)).thenReturn(authState);
        doAnswer(invocation -> {
            assertEquals("admin-account", UserContext.getAccount());
            assertEquals("管理员", UserContext.getUserName());
            assertEquals(tenantId, UserContext.getTenantId());
            assertEquals(0L == tenantId, UserContext.isAdmin());
            assertEquals(0L == tenantId, UserContext.getGrantedRoles().containsKey(10L));
            assertEquals(0L == tenantId ? 1 : 0, UserContext.current().getDataScopes().size());
            assertFalse(UserContext.isPlatformAdmin());
            assertFalse(UserContext.isTenantAdmin());
            return null;
        }).when(filterChain).doFilter(request, response);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(jwtUtil, never()).getRoles("mock-token");
    }

    /**
     * 构造测试所需的认证配置。
     */
    private JwtAccessProperties jwtAccess() {
        var access = new JwtAccessProperties();
        access.setPaths(new String[]{"/api/**"});
        return access;
    }

    private AuthConfig buildEvaConfig() {
        AuthConfig evaConfig = new AuthConfig();

        Auth auth = evaConfig.getAuth();
        auth.setPermit(new String[0]);

        return evaConfig;
    }
}

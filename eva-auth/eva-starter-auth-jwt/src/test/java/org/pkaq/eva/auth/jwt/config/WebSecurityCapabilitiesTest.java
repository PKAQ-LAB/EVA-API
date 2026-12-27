package org.pkaq.eva.auth.jwt.config;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.authentication.ctrl.RegistrationCtrl;
import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.filter.JwtAuthFilter;
import org.pkaq.eva.auth.jwt.authentication.service.AccountRegistrationService;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.Auth;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.IAccountRegistration;
import org.pkaq.eva.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.eva.auth.spi.IResourcePermissionQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

/**
 * 使用真实 Spring Security 过滤链验证能力开关的 HTTP 边界。
 *
 * @author PKAQ
 * @date 2026-10-07
 */
class WebSecurityCapabilitiesTest {
    private static AuthConfig testConfig;

    @Test
    void unconfiguredCorsAllowsAnyOriginWithoutCrossOriginCredentials() throws Exception {
        try (var context = createContext(true)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            mvc.perform(options("/auth/login")
                            .header("Origin", "https://example.com")
                            .header("Access-Control-Request-Method", "POST")
                            .header("Access-Control-Request-Headers", "content-type,x-eva-request"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                    .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        }
    }

    @Test
    void browserWritesRequireProofAndNativeCannotMixBrowserCredentials() throws Exception {
        try (var context = createContext(true)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var access = new jakarta.servlet.http.Cookie("access_token", "fixture");
            mvc.perform(post("/auth/login")).andExpect(status().isForbidden());
            mvc.perform(post("/auth/logout").cookie(access)).andExpect(status().isForbidden());
            mvc.perform(get("/auth/session").cookie(access, access)).andExpect(status().isForbidden());
            mvc.perform(post("/auth/native/login").header("Sec-Fetch-Mode", "cors")).andExpect(status().isForbidden());
            mvc.perform(get("/auth/session").cookie(access).header("Authorization", "Bearer fixture"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void disabledRegistrationCannotBeOpenedByAnonymousWildcard() throws Exception {
        try (var context = createContext(true)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            assertTrue(mvc.perform(post("/auth/register").contentType("application/json")
                            .content("{\"account\":\"demo\",\"password\":\"Password123\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
                    .contains("\"success\":false"));
            verifyNoInteractions(context.getBean(IAccountRegistration.class));
        }
    }

    @Test
    void enabledRegistrationBypassesOldJwtAndDoesNotAutoLogin() throws Exception {
        try (var context = createContext(true, true)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            when(context.getBean(TokenUtils.class).getToken(any())).thenReturn("expired-old-token");
            mvc.perform(post("/auth/register").contentType("application/json")
                            .content("{\"account\":\"demo\",\"password\":\"Password123\",\"nickName\":\"昵称\"}"))
                    .andExpect(status().isOk()).andExpect(content().string(
                            org.hamcrest.Matchers.containsString("\"data\":\"7\"")));
            verifyNoInteractions(context.getBean(JwtUtil.class), context.getBean(TokenUtils.class));
            assertNull(UserContext.currentOrNull());
            assertTrue(mvc.perform(get("/auth/register")).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString().contains("\"success\":false"));
        }
    }

    @Test
    void disabledAuthenticationOnlyAllowsExplicitPublicEndpoints() throws Exception {
        try (var context = createContext(false)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            mvc.perform(get("/public/ping")).andExpect(status().isOk()).andExpect(content().string("ok"));
            assertTrue(mvc.perform(get("/sys/user/list")).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString().contains("\"success\":false"));
            assertTrue(mvc.perform(get("/auth/getAlpha")).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString().contains("\"success\":false"));
            assertNull(UserContext.currentOrNull());
        }
    }

    @Test
    void defaultAuthenticationRejectsAnonymousAndAcceptsValidJwt() throws Exception {
        try (var context = createContext(true)) {
            MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            assertTrue(mvc.perform(get("/sys/user/list")).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString().contains("\"success\":false"));
            JwtUtil jwt = context.getBean(JwtUtil.class);
            when(context.getBean(TokenUtils.class).getToken(any())).thenReturn("valid-token");
            when(jwt.valid("valid-token")).thenReturn(true);
            when(jwt.isAccessToken("valid-token")).thenReturn(true);
            when(jwt.getSessionId("valid-token")).thenReturn("test-session");
            when(context.getBean(CacheTokenUtil.class).matchesChannelToken(0L, 7L, "test-session",
                    "web", "valid-token", false)).thenReturn(true);
            when(jwt.getUid("valid-token")).thenReturn(7L);
            when(jwt.getAccount("valid-token")).thenReturn("demo");
            AccountSnapshot user = new AccountSnapshot();
            user.setFrozen(FrozenEnumm.UN_FROZEN);
            user.setPermVer(0L);
            when(context.getBean(IAccountQuery.class).getAccountState(7L)).thenReturn(user);
            mvc.perform(get("/sys/user/list")).andExpect(status().isOk()).andExpect(content().string("ok"));
            assertNull(UserContext.currentOrNull());
        }
    }

    private AnnotationConfigWebApplicationContext createContext(boolean enabled) {
        return createContext(enabled, false);
    }

    private AnnotationConfigWebApplicationContext createContext(boolean enabled, boolean registration) {
        testConfig = new AuthConfig();
        testConfig.getAuth().getRegistration().setEnabled(registration);
        testConfig.getAuth().getAuthentication().setEnabled(enabled);
        Auth.OpenApi openApi = new Auth.OpenApi();
        openApi.setEnabled(false);
        testConfig.getAuth().setOpenApi(openApi);
        testConfig.getAuth().setAnonymous(new String[]{"/public/**", "/auth/**"});
        var context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestBeans.class);
        context.refresh();
        return context;
    }

    @Configuration
    @EnableWebMvc
    @Import({WebSecurityConfig.class, RegistrationCtrl.class, AccountRegistrationService.class})
    static class TestBeans {
        @Bean Jwt jwtSettings() { return new Jwt(); }
        @Bean JwtAccessProperties jwtAccess() { return new JwtAccessProperties(); }
        @Bean AuthConfig evaConfig() { return testConfig; }
        @Bean I18NHelper i18nHelper() {
            return mock(I18NHelper.class);
        }
        @Bean DispatcherServletPath dispatcherServletPath() { return () -> "/"; }
        @Bean AuthenticationManager authenticationManager() { return mock(AuthenticationManager.class); }
        @Bean JwtUtil jwtUtil() { return mock(JwtUtil.class); }
        @Bean CacheTokenUtil cacheTokenUtil() { return mock(CacheTokenUtil.class); }
        @Bean TokenUtils tokenUtils() { return mock(TokenUtils.class); }
        @Bean IAccountQuery authUserService() { return mock(IAccountQuery.class); }
        @Bean IAccountRegistration accountRegistration() {
            IAccountRegistration registration = mock(IAccountRegistration.class);
            when(registration.create(any(), any(), any())).thenReturn(7L);
            return registration;
        }
        @Bean ITenantIdentityResolver tenantLoginResolver() { return mock(ITenantIdentityResolver.class); }
        @Bean ITenantAuthRouter tenantAuthRoutingService() { return mock(ITenantAuthRouter.class); }
        @Bean AppKeyAuthenticationFilter appKeyFilter() { return mock(AppKeyAuthenticationFilter.class); }
        @Bean UrlAuthenticationSuccessHandler successHandler() { return mock(UrlAuthenticationSuccessHandler.class); }
        @Bean UrlAuthenticationFailureHandler failureHandler() { return mock(UrlAuthenticationFailureHandler.class); }
        @Bean UrlLogoutSuccessHandler logoutHandler() { return mock(UrlLogoutSuccessHandler.class); }
        @Bean UrlAccessDeniedHandler deniedHandler() { return new UrlAccessDeniedHandler(); }
        @Bean UnauthorizedHandler unauthorizedHandler() { return new UnauthorizedHandler(); }
        @Bean TestEndpoints endpoints() { return new TestEndpoints(); }
        @Bean JwtAuthFilter jwtAuthFilter() {
            return new JwtAuthFilter(jwtUtil(), testConfig, cacheTokenUtil(), tokenUtils(), authUserService(),
                    new ResourceAuthorizationService(testConfig, mock(IResourcePermissionQuery.class)),
                    tenantLoginResolver(), tenantAuthRoutingService(),
                    new AuthPermissionContextService(testConfig, mock(IPermissionSnapshotQuery.class),
                            tenantAuthRoutingService(), mock(IAccountProfileQuery.class)), jwtAccess());
        }
    }

    @RestController
    static class TestEndpoints {
        @GetMapping({"/public/ping", "/sys/user/list", "/auth/getAlpha"})
        String ping() { return "ok"; }
    }
}

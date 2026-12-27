package org.pkaq.eva.auth.jwt.authentication;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.pkaq.eva.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.jwt.adapter.redis.RedisSessionStore;
import org.pkaq.eva.auth.jwt.authentication.ctrl.TokenCtrl;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.filter.JwtAuthFilter;
import org.pkaq.eva.auth.jwt.authentication.service.JwtUserDetailsService;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.config.WebSecurityConfig;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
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
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.cache.config.EvaCacheProperties;
import org.pkaq.eva.cache.config.RedisConfiguration;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.web.client.ClientInfoResolver;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 在真实 Spring Security 过滤链、BCrypt 和独立本机 Redis 上验证 Web 和原生 JWT 协议。
 * 合成账号查询替代数据库，成功登录与退出仍经过正常的审计接口。
 */
@EnabledIfEnvironmentVariable(named = "EVA_TEST_REDIS_PORT", matches = "[0-9]+")
class JwtHttpRedisTest {
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String ACCOUNT = "jwt-http-fixture";
    private static final String LOGIN = "{\"account\":\"jwt-http-fixture\",\"password\":\"fixture-password\"}";

    @Test
    void twoDevicesRefreshAfterActualAccessExpiryAndLogoutIndependently() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(Fixture.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var jwt = context.getBean(JwtUtil.class);
            var store = context.getBean(CacheTokenUtil.class);
            var web = perform(mvc, post("/auth/login").header("X-EVA-Request", "1")
                    .contentType("application/json").content(LOGIN));
            var mobile = new MockHttpServletResponse();
            var mobileRequest = new MockHttpServletRequest("POST", "/meeting/auth/password/login");
            var user = context.getBean(JwtUserDetailsService.class).loadUserByUsername(ACCOUNT);
            context.getBean(UrlAuthenticationSuccessHandler.class).onNativeAuthenticationSuccess(
                    mobileRequest, mobile, UsernamePasswordAuthenticationToken.authenticated(
                            user, null, user.getAuthorities()));
            assertTrue(json(web).path("success").asBoolean());
            assertTrue(json(mobile).path("success").asBoolean());
            Cookie browserAccess = web.getCookie("access_token");
            Cookie browserRefresh = web.getCookie("refresh_token");
            assertTrue(browserAccess.isHttpOnly());
            assertTrue(browserRefresh.isHttpOnly());
            assertEquals("/auth", browserRefresh.getPath());
            assertFalse(json(web).path("data").hasNonNull("access_token"));
            assertFalse(json(web).path("data").hasNonNull("refresh_token"));
            assertEquals(0, mobile.getCookies().length);
            String access = token(mobile, "access_token");
            String refresh = token(mobile, "refresh_token");
            String webId = jwt.getSessionId(browserAccess.getValue());
            String nativeId = jwt.getSessionId(access);
            try {
                assertNotEquals(webId, nativeId);
                assertEquals("native", ((java.util.Map<?, ?>) store.getToken(0L, 811L, nativeId)).get("channel"));
                assertAccount(perform(mvc, get("/auth/session").cookie(browserAccess)));
                assertAccount(perform(mvc, get("/auth/session").header("Authorization", "Bearer " + access)));
                var early = perform(mvc, post("/auth/getAlpha").cookie(browserRefresh).header("X-EVA-Request", "1"));
                assertEquals(409, early.getStatus());
                assertFalse(json(early).path("success").asBoolean());
                assertEquals(0, early.getCookies().length);

                // 等待服务端实际签发的两个 AT 到期，避免通过改 Redis 或伪造凭据制造过期。
                long expires = Math.max(jwt.getExpirationDateFromToken(access).getTime(),
                        jwt.getExpirationDateFromToken(browserAccess.getValue()).getTime());
                Thread.sleep(Math.max(0L, expires - System.currentTimeMillis()) + 25);
                var expired = perform(mvc, get("/auth/session").header("Authorization", "Bearer " + access));
                assertFalse(json(expired).path("success").asBoolean());
                assertEquals("1", expired.getHeader("X-EVA-Auth-Rejected"));
                var refreshed = perform(mvc, post("/auth/getAlpha").cookie(browserRefresh).header("X-EVA-Request", "1"));
                assertTrue(json(refreshed).path("success").asBoolean());
                assertFalse(json(refreshed).path("data").hasNonNull("access_token"));
                Cookie nextWeb = refreshed.getCookie("access_token");
                assertAccount(perform(mvc, get("/auth/session").cookie(nextWeb)));

                var winner = compete(mvc, refresh);
                String next = token(winner, "access_token");
                String nextRefresh = token(winner, "refresh_token");
                assertEquals(nativeId, jwt.getSessionId(next));
                assertEquals(jwt.getExpirationDateFromToken(refresh), jwt.getExpirationDateFromToken(nextRefresh));
                assertAccount(perform(mvc, get("/auth/session").header("Authorization", "Bearer " + next)));
                var logout = perform(mvc, post("/auth/logout").cookie(browserAccess, browserRefresh).header("X-EVA-Request", "1"));
                assertTrue(json(logout).path("success").asBoolean());
                assertEquals(0, logout.getCookie("access_token").getMaxAge());
                assertFalse(json(perform(mvc, get("/auth/session").cookie(nextWeb))).path("success").asBoolean());
                assertAccount(perform(mvc, get("/auth/session").header("Authorization", "Bearer " + next)));
                assertTrue(json(perform(mvc, post("/auth/logout").header("Authorization", "Bearer " + next)))
                        .path("success").asBoolean());
                assertFalse(json(perform(mvc, get("/auth/session").header("Authorization", "Bearer " + next)))
                        .path("success").asBoolean());
            } finally {
                store.removeToken(0L, 811L, webId);
                store.removeToken(0L, 811L, nativeId);
            }
        }
    }

    private MockHttpServletResponse compete(MockMvc mvc, String refresh) throws Exception {
        var ready = new CountDownLatch(2);
        Callable<MockHttpServletResponse> refreshCall = () -> {
            ready.countDown();
            ready.await();
            return perform(mvc, post("/auth/getAlpha").header("Authorization", "Bearer " + refresh));
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(refreshCall, refreshCall));
            var first = results.getFirst().get();
            var second = results.getLast().get();
            assertEquals(List.of(200, 409), java.util.stream.Stream.of(first, second)
                    .map(MockHttpServletResponse::getStatus).sorted().toList());
            var loser = first.getStatus() == 409 ? first : second;
            assertFalse(json(loser).path("success").asBoolean());
            assertFalse(json(loser).path("data").hasNonNull("refresh_token"));
            return first.getStatus() == 200 ? first : second;
        }
    }

    private MockHttpServletResponse perform(MockMvc mvc, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse reply) throws Exception {
        return JSON.readTree(reply.getContentAsByteArray());
    }

    private String token(MockHttpServletResponse reply, String field) throws Exception {
        JsonNode value = json(reply).path("data").path(field);
        assertTrue(value.isString() && !value.stringValue().isBlank());
        return value.stringValue();
    }

    private void assertAccount(MockHttpServletResponse reply) throws Exception {
        assertEquals(200, reply.getStatus());
        assertEquals(ACCOUNT, json(reply).at("/data/user_info/account").asString());
    }

    @Configuration
    @EnableWebMvc
    @Import({WebSecurityConfig.class, TokenCtrl.class, JwtAuthFilter.class, JwtUtil.class,
            CacheTokenUtil.class, RedisSessionStore.class, TokenUtils.class, ClientInfoResolver.class,
            JwtUserDetailsService.class, LoginAuthenticationProvider.class, AuthPermissionContextService.class,
            ResourceAuthorizationService.class, UrlAuthenticationSuccessHandler.class,
            UrlAuthenticationFailureHandler.class, UrlLogoutSuccessHandler.class, UnauthorizedHandler.class,
            UrlAccessDeniedHandler.class})
    static class Fixture {
        @Bean Jwt jwtSettings() {
            var jwt = new Jwt();
            jwt.setSecret("synthetic-local-fixture-only-redis-transport");
            jwt.setAlphaTtl(8_000L);
            jwt.setBravoTtl(120_000L);
            return jwt;
        }

        @Bean JwtAccessProperties jwtAccess() {
            // 限定普通业务认证路径时，管理当前会话的入口仍需验证身份。
            var jwtPaths = new JwtAccessProperties();
            jwtPaths.setPaths(new String[]{"/sys/**"});
            return jwtPaths;
        }

        @Bean AuthConfig config() {
            var config = new AuthConfig();
            var api = new Auth.OpenApi();
            api.setEnabled(false);
            config.getAuth().setOpenApi(api);
            return config;
        }

        @Bean DispatcherServletPath dispatcherServletPath() { return () -> "/"; }
        @Bean I18NHelper i18nHelper() { return new I18NHelper(new StaticMessageSource()); }
        @Bean BCryptPasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
        @Bean ILoginAudit loginAudit() { return mock(ILoginAudit.class); }
        @Bean IAccountProfileQuery profiles() { return mock(IAccountProfileQuery.class); }
        @Bean IPermissionSnapshotQuery scopes() { return mock(IPermissionSnapshotQuery.class); }
        @Bean IResourcePermissionQuery resources() { return mock(IResourcePermissionQuery.class); }
        @Bean AppKeyAuthenticationFilter appKeys() { return mock(AppKeyAuthenticationFilter.class); }

        @Bean LettuceConnectionFactory connection() {
            return new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("EVA_TEST_REDIS_PORT")));
        }

        @Bean RedisTemplate<Object, Object> redisTemplate(LettuceConnectionFactory connection) {
            return new RedisConfiguration(new EvaCacheProperties()).redisTemplate(connection);
        }

        @Bean ITenantIdentityResolver tenants() {
            var tenants = mock(ITenantIdentityResolver.class);
            when(tenants.resolveId(0L)).thenReturn(new TenantLoginIdentity(0L, 0L));
            return tenants;
        }

        @Bean ITenantAuthRouter routing() {
            return new ITenantAuthRouter() {
                @Override
                public <T> T execute(Long tenantId, Supplier<T> action) {
                    return action.get();
                }
            };
        }

        @Bean IAccountQuery accounts(BCryptPasswordEncoder encoder) {
            var user = new AccountSnapshot();
            user.setId(811L);
            user.setTenantId(0L);
            user.setAccount(ACCOUNT);
            user.setPassword(encoder.encode("fixture-password"));
            user.setPermVer(1L);
            var accounts = mock(IAccountQuery.class);
            when(accounts.getAccount(ACCOUNT)).thenReturn(user);
            when(accounts.getAccountState(811L)).thenReturn(user);
            return accounts;
        }
    }
}

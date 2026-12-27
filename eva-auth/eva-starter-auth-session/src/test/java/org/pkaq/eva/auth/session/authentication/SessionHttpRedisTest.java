package org.pkaq.eva.auth.session.authentication;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.adapter.redis.RedisSessionStore;
import org.pkaq.eva.auth.session.authentication.ctrl.SessionCtrl;
import org.pkaq.eva.auth.session.authentication.domain.AccountDetails;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.session.authentication.filter.UserSessionFilter;
import org.pkaq.eva.auth.session.authentication.provider.LoginRequestFilter;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.web.client.ClientInfoResolver;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 通过真实 HTTP 过滤器、控制器和隔离 Redis 演练双端协议，身份和审计适配器使用合成账户。 */
@EnabledIfEnvironmentVariable(named = "EVA_TEST_SESSION_REDIS_PORT", matches = "[0-9]+")
class SessionHttpRedisTest {
    @Test
    void webAndNativeLoginStatusRotationAndLogout() throws Exception {
        int port = Integer.parseInt(System.getenv("EVA_TEST_SESSION_REDIS_PORT"));
        var factory = new LettuceConnectionFactory("127.0.0.1", port);
        factory.afterPropertiesSet();
        try {
            var config = new AuthConfig();
            config.getAuth().getSession().setRotationInterval(Duration.ofMillis(1));
            config.getAuth().getSession().setIdleTimeout(Duration.ofSeconds(15));
            config.getAuth().getSession().setAbsoluteTimeout(Duration.ofSeconds(30));
            var transport = new SessionTransport(config);
            var store = new RedisSessionStore(new StringRedisTemplate(factory), config);
            var audit = mock(ILoginAudit.class);
            var resolver = mock(ITenantIdentityResolver.class);
            when(resolver.resolveId(0L)).thenReturn(new TenantLoginIdentity(0L, 0L));
            var principal = new AccountDetails(7L, "test", 0L, "", 0L, "合成用户", "", false, List.of());
            var accounts = mock(IAccountQuery.class);
            when(accounts.getAccountState(7L)).thenReturn(new AccountSnapshot());
            var permissions = mock(AuthPermissionContextService.class);
            when(permissions.buildUser(eq(7L), eq(0L), eq("test"), any()))
                    .thenReturn(new CurrentUser().setUserId(7L).setRolesMap(Map.of()));
            var handler = new UrlAuthenticationSuccessHandler(config, audit, store, resolver,
                    mock(ClientInfoResolver.class), transport);
            var login = new LoginRequestFilter("/auth/login", supplied ->
                    UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()),
                    handler, new UrlAuthenticationFailureHandler(audit), config, resolver);
            var filter = new UserSessionFilter(config, store, transport, accounts,
                    mock(ResourceAuthorizationService.class), resolver, null, permissions);
            var mvc = MockMvcBuilders.standaloneSetup(new SessionCtrl(store, transport, config, audit))
                    .addFilters(filter, login).build();
            var browser = mvc.perform(post("/auth/login").header("X-EVA-Request", "1")
                            .contentType("application/json").content("{\"account\":\"test\",\"password\":\"fixture\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.session_token").doesNotExist())
                    .andExpect(cookie().httpOnly("eva_session", true)).andReturn().getResponse().getCookie("eva_session");
            // 服务器空闲上限为 15 秒，活跃会话的浏览器 Cookie 应能保留至 30 秒的绝对期限。
            assertTrue(browser.getMaxAge() > 15 && browser.getMaxAge() <= 30);
            mvc.perform(get("/auth/session").cookie(browser)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.user_info.account").value("test"));
            mvc.perform(post("/auth/rotate").cookie(browser).header("Origin", "https://foreign.example"))
                    .andExpect(status().isForbidden());
            var updated = mvc.perform(post("/auth/rotate").cookie(browser).header("X-EVA-Request", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.generation").value(2))
                    .andExpect(jsonPath("$.data.session_token").doesNotExist())
                    .andReturn().getResponse().getCookie("eva_session");
            assertNotEquals(browser.getValue(), updated.getValue());
            mvc.perform(get("/auth/session").cookie(browser)).andExpect(status().isUnauthorized());
            var nativeReply = mvc.perform(post("/auth/native/login").contentType("application/json")
                            .content("{\"account\":\"test\",\"password\":\"fixture\"}"))
                    .andExpect(status().isOk()).andExpect(cookie().doesNotExist("eva_session"))
                    .andExpect(jsonPath("$.data.session_token").isString()).andReturn().getResponse();
            var secret = JsonMapper.shared().readTree(nativeReply.getContentAsString())
                    .at("/data/session_token").asString();
            mvc.perform(get("/auth/session").cookie(new Cookie("eva_session", secret))).andExpect(status().isUnauthorized());
            // 旧凭据不可续期、切换渠道或注销已有的新会话。
            mvc.perform(post("/auth/rotate").cookie(browser).header("X-EVA-Request", "1"))
                    .andExpect(status().isUnauthorized()).andExpect(cookie().doesNotExist("eva_session"));
            mvc.perform(post("/auth/logout").header("Authorization", "Bearer " + browser.getValue()))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/auth/logout").cookie(browser).header("X-EVA-Request", "1"))
                    .andExpect(status().isUnauthorized()).andExpect(cookie().doesNotExist("eva_session"));
            mvc.perform(get("/auth/session").cookie(updated)).andExpect(status().isOk());
            mvc.perform(post("/auth/logout").cookie(updated).header("X-EVA-Request", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.session_token").doesNotExist())
                    .andExpect(cookie().maxAge("eva_session", 0));
            mvc.perform(get("/auth/session").cookie(browser)).andExpect(status().isUnauthorized());
            mvc.perform(get("/auth/session").cookie(updated)).andExpect(status().isUnauthorized());
            mvc.perform(get("/auth/session").header("Authorization", "Bearer " + secret))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.user_info.account").value("test"));
            mvc.perform(post("/auth/logout").header("Authorization", "Bearer " + secret))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        } finally {
            SecurityContextHolder.clearContext();
            factory.destroy();
        }
    }
}

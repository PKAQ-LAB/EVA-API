package org.pkaq.eva.auth.jwt.authentication.entrypoint;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.jwt.authentication.domain.JwtUserDetail;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 使用真实登录成功处理器与ResponseUtil验证外层能力及原登录数据结构。
 *
 * @author PKAQ
 * @date 2026-10-28
 */
class AuthLoginCapabilityTest {
    @Test
    void serializesCurrentEnable() throws Exception {
        AuthConfig config = new AuthConfig();
        JwtUtil jwt = mock(JwtUtil.class);
        Jwt properties = new Jwt();
        when(jwt.jwtConfig()).thenReturn(properties);
        ITenantIdentityResolver resolver = mock(ITenantIdentityResolver.class);
        when(resolver.resolveId(0L)).thenReturn(new TenantLoginIdentity(0L, 0L));
        JwtUserDetail user = new JwtUserDetail(9L, "synthetic-login", 0L, "synthetic-password", 0L,
                "合成用户", "合成别名", false, List.of());
        user.setRoleIds(List.of());
        when(jwt.newSessionId()).thenReturn("synthetic-session");
        when(jwt.build(properties.getAlphaTtl(), 9L, user.getAccount(), List.of(), 0L,
                0L, 0L, "synthetic-session")).thenReturn("synthetic-access");
        when(jwt.buildRefreshToken(properties.getBravoTtl(), 9L, user.getAccount(), List.of(), 0L,
                0L, 0L, "synthetic-session")).thenReturn("synthetic-refresh");
        user.setProfileName("档案姓名");
        ILoginAudit audit = mock(ILoginAudit.class);
        UrlAuthenticationSuccessHandler handler = new UrlAuthenticationSuccessHandler(jwt, config,
                audit, mock(CacheTokenUtil.class), resolver);
        when(jwt.getExpirationDateFromToken("synthetic-refresh")).thenReturn(new java.util.Date(System.currentTimeMillis() + 60000));
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(user);
        for (boolean enabled : new boolean[] {true, false}) {
            for (boolean dataEnabled : new boolean[] {true, false}) {
                config.getDataPermission().setEnable(dataEnabled);
                config.getResourcePermission().setEnable(enabled);
                config.getResourcePermission().setStrict(!enabled);
                MockHttpServletResponse response = new MockHttpServletResponse();
                var request = new MockHttpServletRequest();
                handler.onAuthenticationSuccess(request, response, authentication);
                verify(audit).saveSuccess(eq(request), eq(0L), eq(9L), eq("synthetic-login"),
                        anyString(), eq("档案姓名"));
                JsonNode json = JsonMapper.shared().readTree(response.getContentAsString());
                assertTrue(json.path("success").booleanValue());
                assertTrue(json.path("resourcePermissionEnabled").isBoolean());
                assertEquals(enabled, json.path("resourcePermissionEnabled").booleanValue());
                assertTrue(json.path("dataPermissionEnabled").isBoolean());
                assertEquals(dataEnabled, json.path("dataPermissionEnabled").booleanValue());
                assertEquals("0x00203-00002", json.path("code").stringValue());
                assertTrue(json.path("data").isObject());
                assertFalse(json.path("data").hasNonNull("access_token"));
                assertTrue(response.getCookie("access_token").isHttpOnly());
                assertFalse(json.path("data").hasNonNull("refresh_token"));
                assertTrue(response.getCookie("refresh_token").isHttpOnly());
                assertEquals("synthetic-login", json.path("data").path("user_info").path("account").stringValue());
                assertFalse(json.path("data").has("resourcePermissionEnabled"));
                assertFalse(json.has("mtype"));
                assertFalse(json.has("args"));
            }
        }
    }

    @Test
    void rejectsFailedCapability() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new UrlAuthenticationFailureHandler(mock(ILoginAudit.class)).onAuthenticationFailure(
                new MockHttpServletRequest(), response, new BadCredentialsException("合成登录失败"));
        JsonNode json = JsonMapper.shared().readTree(response.getContentAsString());
        assertFalse(json.path("success").booleanValue());
        assertFalse(json.has("resourcePermissionEnabled"));
        assertFalse(json.has("dataPermissionEnabled"));
        assertThrows(IllegalArgumentException.class,
                () -> AuthBootstrapResponse.fromSuccess(Response.failure("合成失败"), false, false));
        assertThrows(IllegalArgumentException.class, () -> AuthBootstrapResponse.fromSuccess(null, false, false));
    }

    @Test
    void preservesMetadataAndFalse() throws Exception {
        Object[] args = {"合成欢迎参数"};
        Response<List<String>> original = Response.success(List.of("合成数据"));
        original.setCode("synthetic-success");
        original.setMessage("合成消息{0}");
        original.setMtype("synthetic-message-type");
        original.setArgs(args);
        AuthBootstrapResponse<List<String>> snapshot = AuthBootstrapResponse.fromSuccess(original, false, false);
        assertEquals(original.getCode(), snapshot.getCode());
        assertEquals(original.getMessage(), snapshot.getMessage());
        assertSame(original.getMtype(), snapshot.getMtype());
        assertSame(args, snapshot.getArgs());
        assertSame(original.getData(), snapshot.getData());
        JsonMapper mapper = JsonMapper.builder()
                .changeDefaultPropertyInclusion(inclusion -> JsonInclude.Value.construct(
                        JsonInclude.Include.NON_DEFAULT, JsonInclude.Include.NON_DEFAULT))
                .build();
        JsonNode json = mapper.readTree(mapper.writeValueAsString(snapshot));
        assertTrue(json.path("resourcePermissionEnabled").isBoolean());
        assertFalse(json.path("resourcePermissionEnabled").booleanValue());
        assertTrue(json.path("dataPermissionEnabled").isBoolean());
        assertFalse(json.path("dataPermissionEnabled").booleanValue());
        assertFalse(json.has("mtype"));
        assertFalse(json.has("args"));
    }
}

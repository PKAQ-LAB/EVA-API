package org.pkaq.eva.auth.session.authentication.ctrl;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.PlatformCapabilities;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.SessionFixtures;
import org.pkaq.eva.auth.session.authentication.vo.LoginSuccessVo;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionKey;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 校验浏览器和原生通道的会话恢复、轮换与退出边界。
 */
class SessionCtrlTest {
    // 当前设备的会话配置
    private final AuthConfig config = new AuthConfig();

    // 模拟设备会话存储
    private final IAuthSessionStore store = mock(IAuthSessionStore.class);

    // 模拟登录审计
    private final ILoginAudit audit = mock(ILoginAudit.class);

    // 与生产环境共用的通道识别和凭据签发组件
    private final SessionTransport transport = new SessionTransport(config);

    // 待验证的会话接口
    private final SessionCtrl controller = new SessionCtrl(store, transport, config, audit);

    // 轮换前凭据
    private final SessionKey first = SessionKey.create();

    // 登录时保存的会话快照
    private final SessionDecision state = SessionFixtures.read("account", 0, 1, 0);

    // 过滤器已重新校验的请求身份
    private final CurrentUser current = new CurrentUser().setUserId(1L).setTenantId(0L);

    /**
     * 验证状态恢复仅提供当前授权。
     * 管理资格撤销后不再返回原角色和能力，同时保留普通资料且不修改存储快照。
     */
    @Test
    void statusUsesAuthenticatedSnapshotAndNeverExportsASecret() {
        var saved = state.session().profile().user();
        saved.setAuthorities(List.of("ROLE_ADMIN"));
        saved.setCapabilities(Set.of(PlatformCapabilities.TENANT_INSPECT));
        current.setRolesMap(Map.of(2L, new CurrentUser.GrantedRoles("只读", "ROLE_READER")));
        var response = new MockHttpServletResponse();
        UserContext.runWith(current, () -> {
            var result = controller.getSession(state.session(), response);
            var info = assertInstanceOf(LoginSuccessVo.class, result.getData()).userInfo();
            assertNotSame(saved, info);
            assertEquals("account", info.getAccount());
            assertEquals(List.of("ROLE_READER"), info.getAuthorities());
            assertEquals(Set.of(), info.getCapabilities());
            String json = JsonUtil.toJson(result);
            assertTrue(json.contains("user_info"));
            assertFalse(json.contains("session_token"));
        });
        assertEquals(List.of("ROLE_ADMIN"), saved.getAuthorities());
        assertEquals(Set.of(PlatformCapabilities.TENANT_INSPECT), saved.getCapabilities());
        assertEquals("no-store", response.getHeader("Cache-Control"));
        verifyNoInteractions(store, audit);
    }

    /**
     * 验证原生通道成功轮换。
     * 仅返回换发的凭据和当前资格，不写网页凭据或复用登录时的旧角色。
     */
    @Test
    void nativeRotateExportsOnlySuccessorAndNeverSetsCookie() {
        state.session().profile().user().setAuthorities(List.of("ROLE_READER"));
        current.setRolesMap(Map.of(3L, new CurrentUser.GrantedRoles("平台管理员", "ROLE_ADMIN")))
                .setCapabilities(Set.of(PlatformCapabilities.TENANT_INSPECT));
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + first.wireValue());
        var next = SessionKey.create();
        when(store.rotate(any(), eq("native"))).thenReturn(new SessionDecision("rotated", state.session(), next));
        var response = new MockHttpServletResponse();
        UserContext.runWith(current, () -> {
            var result = controller.rotateSession(state.session(), request, response);
            var info = assertInstanceOf(LoginSuccessVo.class, result.getData()).userInfo();
            assertEquals(List.of("ROLE_ADMIN"), info.getAuthorities());
            assertEquals(Set.of(PlatformCapabilities.TENANT_INSPECT), info.getCapabilities());
            String json = JsonUtil.toJson(result);
            assertTrue(json.contains(next.wireValue()));
            assertFalse(json.contains(first.wireValue()));
        });
        assertEquals(List.of("ROLE_READER"), state.session().profile().user().getAuthorities());
        assertEquals(0, response.getCookies().length);
        verifyNoInteractions(audit);
    }

    /**
     * 验证迟到的浏览器轮换请求。
     * 存储拒绝旧凭据后仅返回失效状态，禁止清除已建立的新会话。
     */
    @Test
    void staleRotationDoesNotClearNewBrowserCookie() {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("eva_session", first.wireValue()));
        when(store.rotate(any(), eq("web"))).thenReturn(new SessionDecision("invalid", null, null));
        var response = new MockHttpServletResponse();
        UserContext.runWith(current, () -> {
            var result = controller.rotateSession(state.session(), request, response);
            assertEquals("0x00200-00005", result.getCode());
        });
        verify(store).rotate(any(), eq("web"));
        assertEquals(401, response.getStatus());
        assertEquals(0, response.getCookies().length);
    }

    /**
     * 验证匿名和身份错配时的拒绝行为。
     * 跨用户或跨租户的请求不能读取资料，也不能触发凭据变更。
     */
    @Test
    void rejectsUnrelatedIdentityBeforeRotation() {
        assertIdentityRejected();
        UserContext.runWith(new CurrentUser().setUserId(2L), this::assertIdentityRejected);
        UserContext.runWith(new CurrentUser().setUserId(1L).setTenantId(9L), this::assertIdentityRejected);
        state.session().profile().user().setId(3L);
        UserContext.runWith(current, this::assertIdentityRejected);
        verifyNoInteractions(store, audit);
    }

    /**
     * 断言当前上下文无权使用测试会话。
     * 分别核对恢复和轮换均返回未登录状态且不下发浏览器凭据。
     */
    private void assertIdentityRejected() {
        var status = new MockHttpServletResponse();
        assertFalse(controller.getSession(state.session(), status).isSuccess());
        assertEquals(401, status.getStatus());
        var response = new MockHttpServletResponse();
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("eva_session", first.wireValue()));
        assertFalse(controller.rotateSession(state.session(), request, response).isSuccess());
        assertEquals(401, response.getStatus());
        assertEquals(0, response.getCookies().length);
    }

    /**
     * 验证轮换结果与当前请求的归属。
     * 存储返回其他租户的凭据时禁止向浏览器发送新凭据及用户资料。
     */
    @Test
    void rejectsMismatchedRotationResultBeforeCookieDelivery() {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("eva_session", first.wireValue()));
        var other = SessionFixtures.read("account", 8L, 1L, 0L);
        when(store.rotate(any(), eq("web"))).thenReturn(new SessionDecision("rotated", other.session(),
                SessionKey.create()));
        var response = new MockHttpServletResponse();
        UserContext.runWith(current, () -> {
            var result = controller.rotateSession(state.session(), request, response);
            assertFalse(result.isSuccess());
            assertFalse(JsonUtil.toJson(result).contains("user_info"));
        });
        verify(store).rotate(any(), eq("web"));
        assertEquals(401, response.getStatus());
        assertEquals(0, response.getCookies().length);
    }

    /**
     * 验证设备通道不可混用。
     * 拒绝外站写请求及同时携带两种凭据的请求。
     */
    @Test
    void mixedChannelsAndForeignBrowserWritesAreRejected() {
        var request = new MockHttpServletRequest("POST", "/auth/logout");
        request.addHeader("Origin", "https://outside.example");
        request.addHeader("X-EVA-Request", "1");
        assertFalse(transport.trustedWrite(request));
        assertFalse(transport.nativeRequest(request));
        request.addHeader("Authorization", "Bearer " + first.wireValue());
        request.setCookies(new Cookie("eva_session", first.wireValue()));
        assertThrows(IllegalArgumentException.class, () -> transport.read(request));
    }
}

package org.pkaq.core.auth.authentication.ctrl;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.pkaq.core.auth.SessionFixtures;
import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionKey;
import org.pkaq.core.auth.session.SessionTransport;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.spi.ILoginAudit;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.util.json.JsonUtil;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 轮换、状态和退出在两个客户端渠道使用同一权威存储。 */
class SessionCtrlTest {
    private final EvaConfig config = new EvaConfig();
    private final IAuthSessionStore store = mock(IAuthSessionStore.class);
    private final ILoginAudit audit = mock(ILoginAudit.class);
    private final SessionTransport transport = new SessionTransport(config);
    private final SessionCtrl controller = new SessionCtrl(store, transport, config, audit);
    private final SessionKey first = SessionKey.create();
    private final SessionDecision state = SessionFixtures.read("account", 0, 1, 0);

    @Test
    void statusUsesAuthenticatedSnapshotAndNeverExportsASecret() {
        var response = new MockHttpServletResponse();
        String json = JsonUtil.toJson(controller.getSession(state.session(), response));
        assertTrue(json.contains("user_info"));
        assertFalse(json.contains("session_token"));
        assertEquals("no-store", response.getHeader("Cache-Control"));
        verifyNoInteractions(store, audit);
    }

    @Test
    void nativeRotateExportsOnlySuccessorAndNeverSetsCookie() {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + first.wireValue());
        var next = SessionKey.create();
        when(store.rotate(any(), eq("native"))).thenReturn(new SessionDecision("rotated", state.session(), next));
        var response = new MockHttpServletResponse();
        String json = JsonUtil.toJson(controller.rotateSession(state.session(), request, response));
        assertTrue(json.contains(next.wireValue()));
        assertFalse(json.contains(first.wireValue()));
        assertEquals(0, response.getCookies().length);
        verifyNoInteractions(audit);
    }

    @Test
    void staleRotationDoesNotClearNewBrowserCookie() {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("eva_session", first.wireValue()));
        when(store.rotate(any(), eq("web"))).thenReturn(new SessionDecision("invalid", null, null));
        var response = new MockHttpServletResponse();
        var result = controller.rotateSession(state.session(), request, response);
        assertEquals("0x000-00005", result.getCode());
        assertEquals(401, response.getStatus());
        assertEquals(0, response.getCookies().length);
    }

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

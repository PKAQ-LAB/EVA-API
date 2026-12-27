package org.pkaq.eva.booter.auth.session;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.authentication.ctrl.SessionCtrl;
import org.pkaq.eva.auth.session.authentication.filter.UserSessionFilter;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 无效旧凭据不能撤销会话或要求浏览器覆盖其他标签页刚写入的 Cookie。 */
class LogoutIntegrationTest {
    @Test
    void rejectsAnonymousLogoutWithoutChangingCookies() throws Exception {
        var config = new AuthConfig();
        var transport = new SessionTransport(config);
        var sessions = mock(IAuthSessionStore.class);
        var audit = mock(ILoginAudit.class);
        var filter = new UserSessionFilter(config, sessions, transport, null, null, null, null, null);
        var mvc = MockMvcBuilders.standaloneSetup(new SessionCtrl(sessions, transport, config, audit))
                .addFilters(filter).build();
        mvc.perform(post("/auth/logout").header("X-EVA-Request", "1")
                        .cookie(new Cookie(SessionTransport.COOKIE, "expired")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(cookie().doesNotExist(SessionTransport.COOKIE));
        mvc.perform(get("/auth/logout")).andExpect(status().isUnauthorized());
        verifyNoInteractions(sessions, audit);
    }
}

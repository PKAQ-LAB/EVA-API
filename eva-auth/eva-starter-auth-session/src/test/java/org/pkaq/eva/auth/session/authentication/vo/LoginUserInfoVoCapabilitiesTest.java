package org.pkaq.eva.auth.session.authentication.vo;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.PlatformCapabilities;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.authentication.domain.AccountDetails;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * 登录用户平台能力字段测试。
 *
 * @author PKAQ
 */
class LoginUserInfoVoCapabilitiesTest {
    @Test
    void derivesCapabilityForPlatformAdministratorOnly() {
        AuthConfig config = new AuthConfig();
        config.setMode("platform");
        UrlAuthenticationSuccessHandler handler = new UrlAuthenticationSuccessHandler(
                config, mock(ILoginAudit.class),
                mock(IAuthSessionStore.class), mock(ITenantIdentityResolver.class), null, new SessionTransport(config));
        AccountDetails platformAdmin = user(0L);
        AccountDetails tenantAdmin = user(101L);

        LoginUserInfoVo platformInfo = ReflectionTestUtils.invokeMethod(
                handler, "buildLoginUserInfo", platformAdmin);
        LoginUserInfoVo tenantInfo = ReflectionTestUtils.invokeMethod(
                handler, "buildLoginUserInfo", tenantAdmin);

        assertEquals(Set.of(PlatformCapabilities.TENANT_INSPECT), platformInfo.getCapabilities());
        assertEquals(Set.of(), tenantInfo.getCapabilities());
    }

    private AccountDetails user(long tenantId) {
        return new AccountDetails(1L, "admin", tenantId, "pwd", 0L,
                "管理员", "管理员", false,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }
}

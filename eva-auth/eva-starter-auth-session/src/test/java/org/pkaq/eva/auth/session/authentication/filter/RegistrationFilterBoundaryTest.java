package org.pkaq.eva.auth.session.authentication.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.openapi.security.SignatureValidator;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.spi.IAppCredentialQuery;
import org.pkaq.eva.auth.spi.IOpenApiAudit;
import org.pkaq.eva.core.exception.BizException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 精确公开注册路径不应因残留OpenAPI凭据被认证过滤器阻断。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
class RegistrationFilterBoundaryTest {
    @BeforeEach
    void clearPreviousAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtRegistrationWithEmptyServletPathStripsActualContextAndBypassesTokenRead() throws Exception {
        AuthConfig config = enabledConfig();
        var store = mock(IAuthSessionStore.class);
        var transport = mock(SessionTransport.class);
        var filter = new UserSessionFilter(config, store, transport, null, null, null, null, null);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        verify(chain).doFilter(request, response);
        verifyNoInteractions(store, transport);
    }

    @Test
    void disabledRegistrationDoesNotBypassJwtAuthentication() throws Exception {
        AuthConfig config = enabledConfig();
        config.getAuth().getRegistration().setEnabled(false);
        var transport = org.mockito.Mockito.spy(new SessionTransport(config));
        var filter = new UserSessionFilter(config, null, transport, null, null, null, null, null);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));
        verify(transport).read(request);
    }

    @Test
    void contextFallbackNeverStripsLookalikePrefixAndPreservesServletPath() {
        AuthConfig config = enabledConfig();
        Object[] filters = {new UserSessionFilter(config, null, null, null, null, null, null, null),
                new AppKeyAuthenticationFilter(null, null, null, config)};
        for (Object filter : filters) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/apix/auth/register");
            request.setContextPath("/api");
            assertEquals("/apix/auth/register",
                    ReflectionTestUtils.invokeMethod(filter, "resolveRequestPath", request));
            request.setRequestURI("/api/auth/register");
            assertEquals("/auth/register",
                    ReflectionTestUtils.invokeMethod(filter, "resolveRequestPath", request));
            request.setRequestURI("/api");
            assertEquals("", ReflectionTestUtils.invokeMethod(filter, "resolveRequestPath", request));
            request.setServletPath("/explicit/path");
            assertEquals("/explicit/path",
                    ReflectionTestUtils.invokeMethod(filter, "resolveRequestPath", request));
        }
    }

    @Test
    void disabledRegistrationStillChecksMalformedOpenApiCredentials() {
        AuthConfig config = enabledConfig();
        config.getAuth().getRegistration().setEnabled(false);
        AppKeyAuthenticationFilter filter = new AppKeyAuthenticationFilter(mock(IAppCredentialQuery.class),
                mock(SignatureValidator.class), mock(IOpenApiAudit.class), config);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        var headers = config.getAuth().getOpenApi().getHeaders();
        request.addHeader(headers.getAppKey(), "old-app-key");
        request.addHeader(headers.getTimestamp(), "invalid-timestamp");
        request.addHeader(headers.getSignature(), "bad-signature");
        assertThrows(BizException.class,
                () -> filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class)));
    }

    @Test
    void publicRegistrationBypassesEvenMalformedOpenApiHeaders() throws Exception {
        AuthConfig config = new AuthConfig();
        config.setMode("standalone");
        config.getTenant().setEnable(false);
        config.getAuth().getAuthentication().setEnabled(true);
        config.getAuth().getSession().setEnabled(true);
        config.getAuth().getRegistration().setEnabled(true);
        IAppCredentialQuery credentials = mock(IAppCredentialQuery.class);
        SignatureValidator validator = mock(SignatureValidator.class);
        IOpenApiAudit audit = mock(IOpenApiAudit.class);
        AppKeyAuthenticationFilter filter = new AppKeyAuthenticationFilter(credentials, validator, audit, config);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        var headers = config.getAuth().getOpenApi().getHeaders();
        request.addHeader(headers.getAppKey(), "old-app-key");
        request.addHeader(headers.getTimestamp(), "invalid-timestamp");
        request.addHeader(headers.getSignature(), "bad-signature");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(credentials, validator, audit);
    }

    private AuthConfig enabledConfig() {
        AuthConfig config = new AuthConfig();
        config.setMode("standalone");
        config.getTenant().setEnable(false);
        config.getAuth().getAuthentication().setEnabled(true);
        config.getAuth().getSession().setEnabled(true);
        config.getAuth().getRegistration().setEnabled(true);
        return config;
    }
}

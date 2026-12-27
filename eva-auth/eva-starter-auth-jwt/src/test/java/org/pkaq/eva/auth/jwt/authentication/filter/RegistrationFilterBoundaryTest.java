package org.pkaq.eva.auth.jwt.authentication.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.openapi.security.SignatureValidator;
import org.pkaq.eva.auth.properties.AuthConfig;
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
        TokenUtils tokens = mock(TokenUtils.class);
        JwtUtil jwt = mock(JwtUtil.class);
        JwtAuthFilter filter = new JwtAuthFilter(jwt, config, mock(CacheTokenUtil.class), tokens,
                null, null, null, null, null, new JwtAccessProperties());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        verify(chain).doFilter(request, response);
        verifyNoInteractions(tokens, jwt);
    }

    @Test
    void disabledRegistrationDoesNotBypassJwtAuthentication() throws Exception {
        AuthConfig config = enabledConfig();
        config.getAuth().getRegistration().setEnabled(false);
        TokenUtils tokens = mock(TokenUtils.class);
        JwtAuthFilter filter = new JwtAuthFilter(mock(JwtUtil.class), config, mock(CacheTokenUtil.class), tokens,
                null, null, null, null, null, new JwtAccessProperties());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        request.setContextPath("/api");
        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));
        verify(tokens).getToken(request);
    }

    @Test
    void contextFallbackNeverStripsLookalikePrefixAndPreservesServletPath() {
        AuthConfig config = enabledConfig();
        Object[] filters = {new JwtAuthFilter(null, config, null, null, null, null, null, null, null, new JwtAccessProperties()),
                new AppKeyAuthenticationFilter(null, null, null, config, new JwtAccessProperties())};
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
                mock(SignatureValidator.class), mock(IOpenApiAudit.class), config, new JwtAccessProperties());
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
        config.getAuth().getRegistration().setEnabled(true);
        IAppCredentialQuery credentials = mock(IAppCredentialQuery.class);
        SignatureValidator validator = mock(SignatureValidator.class);
        IOpenApiAudit audit = mock(IOpenApiAudit.class);
        AppKeyAuthenticationFilter filter = new AppKeyAuthenticationFilter(credentials, validator, audit, config, new JwtAccessProperties());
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
        config.getAuth().getRegistration().setEnabled(true);
        return config;
    }
}

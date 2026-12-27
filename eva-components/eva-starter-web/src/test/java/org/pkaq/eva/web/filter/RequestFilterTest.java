package org.pkaq.eva.web.filter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.web.constant.WebConstants;
import org.pkaq.eva.web.properties.Cloud;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 请求来源过滤器测试。
 *
 * @author PKAQ
 */
class RequestFilterTest {

    /**
     * 验证默认关闭网关请求校验。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldAllowRequestWhenCloudCheckIsDisabled() throws Exception {
        EvaWebProperties webProperties = new EvaWebProperties();
        RequestFilter filter = new RequestFilter(webProperties);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    /**
     * 验证开启校验后拒绝未经过网关的请求。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldRejectRequestWithoutGatewayHeaderWhenEnabled() throws Exception {
        RequestFilter filter = new RequestFilter(this.enabledConfig());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setRequestURI("/sys/user/list");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertEquals(403, response.getStatus());
    }

    /**
     * 验证开启校验后允许网关转发的请求。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldAllowGatewayRequestWhenEnabled() throws Exception {
        RequestFilter filter = new RequestFilter(this.enabledConfig());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(WebConstants.X_GATEWAY_HEADER, WebConstants.X_GATEWAY_VALUE);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    /**
     * 验证 CORS 预检请求不需要网关请求头。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldAllowCorsPreflightWithoutGatewayHeader() throws Exception {
        RequestFilter filter = new RequestFilter(this.enabledConfig());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("OPTIONS");
        request.addHeader("Origin", "https://example.test");
        request.addHeader("Access-Control-Request-Method", "GET");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    /**
     * 验证错误派发不会被网关请求头校验二次拦截。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldSkipGatewayCheckForErrorDispatch() throws Exception {
        RequestFilter filter = new RequestFilter(this.enabledConfig());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/failed");
        request.setDispatcherType(DispatcherType.ERROR);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    /**
     * 验证自定义网关请求头名称和值能够生效。
     *
     * @throws Exception 过滤器执行异常
     */
    @Test
    void shouldAllowConfiguredGatewayHeader() throws Exception {
        EvaWebProperties webProperties = this.enabledConfig();
        webProperties.getCloud().setRequestHeader("X-Internal-Gateway");
        webProperties.getCloud().setRequestValue("custom-gateway-request");
        RequestFilter filter = new RequestFilter(webProperties);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Internal-Gateway", "custom-gateway-request");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    private EvaWebProperties enabledConfig() {
        Cloud cloud = new Cloud();
        cloud.setEnable(true);
        EvaWebProperties webProperties = new EvaWebProperties();
        webProperties.setCloud(cloud);
        return webProperties;
    }
}

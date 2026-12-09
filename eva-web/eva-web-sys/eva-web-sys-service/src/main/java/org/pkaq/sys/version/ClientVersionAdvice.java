package org.pkaq.sys.version;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.pkaq.sys.user.ctrl.AuthCtrl;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 字典和菜单先取版本再读快照，避免并发写入让旧快照携带新版本。业务响应在事务结束后取版本。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
@RestControllerAdvice
@RequiredArgsConstructor
public class ClientVersionAdvice implements WebMvcConfigurer, HandlerInterceptor, ResponseBodyAdvice<Object> {
    static final String HEADER = "X-EVA-Version";
    private final ClientVersionStore store;

    /** 快照请求包含可能没有响应体的 304。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/auth/fetchMenus", "/auth/fetchDicts");
    }

    /** 在控制器加载数据前固定快照的版本下界。 */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method && snapshot(method.getMethod().getDeclaringClass(),
                method.getMethod().getName())) {
            String version = currentVersion();
            if (null != version) {
                response.setHeader(HEADER, version);
            }
        }
        return true;
    }

    /** 快照读取前若未能获取版本，不得在响应时补用较新的版本。 */
    @Override
    public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) {
        return null != type.getMethod() && !snapshot(type.getDeclaringClass(), type.getMethod().getName());
    }

    /** 不改变业务响应体和原有项目版本头。 */
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter type, MediaType mediaType,
                                  Class<? extends HttpMessageConverter<?>> converter,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        String version = currentVersion();
        if (null != version) {
            response.getHeaders().set(HEADER, version);
        }
        return body;
    }

    private boolean snapshot(Class<?> controller, String method) {
        return AuthCtrl.class == controller && ("fetchDicts".equals(method) || "fetchMenus".equals(method));
    }

    private String currentVersion() {
        var user = ThreadUserHelper.getCurrentUserOrNull();
        return null == user || user.getUserId() <= 0L ? null : store.getVersion(user.getTenantId());
    }
}

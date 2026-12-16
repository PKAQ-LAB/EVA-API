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

    // 客户端版本号存储服务
    private final ClientVersionStore store;

    /**
     * 快照请求包含可能没有响应体的 304。
     * 将菜单和字典请求纳入业务代码执行前的版本读取。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/auth/fetchMenus", "/auth/fetchDicts");
    }

    /**
     * 在控制器加载数据前固定快照的版本下界。
     * 提前取得当前身份的版本，避免把并发变更误记为已同步。
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 快照接口在读取业务数据前记录客户端版本
        if (handler instanceof HandlerMethod method && snapshot(method.getMethod().getDeclaringClass(),
                method.getMethod().getName())) {
            String version = currentVersion();

            // 取得有效快照版本后通过响应头返回
            if (null != version) {
                response.setHeader(HEADER, version);
            }
        }
        return true;
    }

    /**
     * 快照读取前若未能获取版本，不得在响应时补用较新的版本。
     * 排除已经在请求入口标记过版本的菜单和字典快照。
     */
    @Override
    public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) {
        return null != type.getMethod() && !snapshot(type.getDeclaringClass(), type.getMethod().getName());
    }

    /**
     * 不改变业务响应体和原有项目版本头。
     * 取得有效版本时写入响应头，不改变业务正文。
     */
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter type, MediaType mediaType,
                                  Class<? extends HttpMessageConverter<?>> converter,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        String version = currentVersion();

        // 仅在版本可用时向响应补充刷新标记
        if (null != version) {
            response.getHeaders().set(HEADER, version);
        }
        return body;
    }

    /**
     * 识别菜单及字典初始化请求。
     * 同时核对控制器和方法，防止同名业务方法被误排除。
     */
    private boolean snapshot(Class<?> controller, String method) {
        return AuthCtrl.class == controller && ("fetchDicts".equals(method) || "fetchMenus".equals(method));
    }

    /**
     * 获取当前身份的同步版本。
     * 只为已认证用户读取其所属租户的版本信息。
     */
    private String currentVersion() {
        var user = ThreadUserHelper.getCurrentUserOrNull();
        return null == user || user.getUserId() <= 0L ? null : store.getVersion(user.getTenantId());
    }
}

package org.pkaq.eva.auth.jwt.openapi.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.config.RegistrationPolicy;
import org.pkaq.eva.auth.openapi.consts.OpenApiConsts;
import org.pkaq.eva.auth.openapi.exception.AppKeyAuthenticationException;
import org.pkaq.eva.auth.openapi.security.SignatureValidator;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAppCredentialQuery;
import org.pkaq.eva.auth.spi.IOpenApiAudit;
import org.pkaq.eva.auth.spi.model.AppCredentialSnapshot;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.pkaq.eva.web.filter.CachedBodyHttpServletRequest;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * AppKey认证过滤器
 *
 * @author PKAQ
 */
@Slf4j
@Component
@Order(100)
@RequiredArgsConstructor
public class AppKeyAuthenticationFilter extends OncePerRequestFilter {

    // 开放接口应用凭据查询服务
    private final IAppCredentialQuery appKeyService;

    // 开放接口请求签名校验器
    private final SignatureValidator signatureValidator;

    // 开放接口调用日志服务
    private final IOpenApiAudit openApiCallLogService;

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // JWT 保护路径配置
    private final JwtAccessProperties jwtAccess;

    /**
     * 递归获取指定类型的请求包装
     * 逐层解开包装对象直到取得所需请求类型。
     */
    public static <T> T getNativeRequest(HttpServletRequest request, Class<T> requiredType) {
        // 请求类型匹配时直接返回原生请求
        if (requiredType.isInstance(request)) {
            return requiredType.cast(request);
        }

        // 从包装请求中继续查找底层请求对象
        if (request instanceof ServletRequestWrapper) {
            ServletRequestWrapper wrapper = (ServletRequestWrapper) request;
            ServletRequest wrapped = wrapper.getRequest();

            // 仅沿浏览器请求包装链继续查找缓存正文
            if (wrapped instanceof HttpServletRequest) {
                return getNativeRequest((HttpServletRequest) wrapped, requiredType);
            }
        }

        return null;
    }

    /**
     * 执行开放接口认证。
     * 校验调用凭据、时间和签名，建立应用身份并记录调用结果。
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // 已建立认证身份时跳过应用签名认证
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String requestPath = resolveRequestPath(request);

        // 开放注册入口无需应用密钥
        if (RegistrationPolicy.isPublicRequest(evaConfig, jwtAccess, request.getMethod(), requestPath)) {
            filterChain.doFilter(request, response);
            return;
        }

        var openApiConfig = evaConfig.getAuth().getOpenApi();
        var headerConfig = openApiConfig.getHeaders();
        String appKey = request.getHeader(headerConfig.getAppKey());
        String timestampStr = request.getHeader(headerConfig.getTimestamp());
        String signature = request.getHeader(headerConfig.getSignature());

        log.debug("处理请求 - appKey: {}, 路径: {}, 时间戳: {}", appKey, requestPath, timestampStr);

        // 签名请求头不完整时交由后续认证链处理
        if (appKey == null || timestampStr == null || signature == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long startTime = System.nanoTime();
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampStr);
        } catch (NumberFormatException e) {
            log.warn("无效的时间戳格式: {}", timestampStr);
            this.openApiCallLogService.save(request, null, requestPath, startTime,
                    HttpServletResponse.SC_UNAUTHORIZED, "无效的时间戳格式");
            AuthCodes.OPENAPI_INVALID_TIMESTAMP_FORMAT.newException();
            return;
        }

        AppCredentialSnapshot credential = null;
        try {
            String body = "";
            CachedBodyHttpServletRequest wrapper = getNativeRequest(request, CachedBodyHttpServletRequest.class);

            // 从请求缓存取得参与签名的原始正文
            if (wrapper != null) {
                byte[] buf = wrapper.getCachedBody();
                body = new String(buf, StandardCharsets.UTF_8);
            }

            body = JsonUtil.normalizeJsonBody(body);
            request.setAttribute(OpenApiConsts.REQUEST_BODY, body);

            credential = appKeyService.findCredential(appKey);

            // 应用密钥不存在时拒绝签名认证
            if (credential == null) {
                log.warn("AppKey未找到: {}", appKey);
                AuthCodes.OPENAPI_APP_KEY_NOT_FOUND.newException();
            }

            // 停用或到期的应用凭据不能用于签名
            if (!credential.isValid()) {
                log.warn("无效或过期的AppKey: {}, 状态: {}, 过期时间: {}",
                        appKey, credential.getStatus(), credential.getExpireTime());
                AuthCodes.OPENAPI_INVALID_OR_EXPIRED_APP_KEY.newException();
            }

            boolean validSignature = signatureValidator.validateSignature(
                    appKey,
                    credential.getAppSecret(),
                    timestamp,
                    requestPath,
                    body,
                    signature
            );

            // 签名与请求内容不匹配时拒绝访问
            if (!validSignature) {
                log.warn("无效的签名 - AppKey: {}, 路径: {}", appKey, requestPath);
                AuthCodes.OPENAPI_INVALID_SIGNATURE.newException();
            }

            // 应用未获当前接口授权时禁止调用
            if (!credential.hasApiPermission(requestPath)) {
                log.warn("AppKey无权限访问 - AppKey: {}, 路径: {}", appKey, requestPath);
                AuthCodes.OPENAPI_NO_PERMISSION.newException();
            }

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    credential,
                    null,
                    Collections.singletonList(new SimpleGrantedAuthority("ROLE_API_USER"))
            );
            authentication.setDetails(credential);
            SecurityContextHolder.getContext().setAuthentication(authentication);

            log.info("认证成功 - appKey: {}, 应用: {}, 路径: {}", appKey, credential.getAppName(), requestPath);

            filterChain.doFilter(request, response);
            this.openApiCallLogService.save(request, credential, requestPath, startTime, response.getStatus(), null);

        } catch (AppKeyAuthenticationException e) {
            log.error("认证失败: {}", e.getMessage());
            this.openApiCallLogService.save(request, credential, requestPath, startTime,
                    HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
            AuthCodes.OPENAPI_AUTHENTICATION_FAILED.newException();
        } catch (Exception e) {
            log.error("认证异常错误", e);
            this.openApiCallLogService.save(request, credential, requestPath, startTime,
                    HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
            AuthCodes.OPENAPI_UNEXPECTED_AUTH_ERROR.newException();
        }
    }

    /**
     * 判断是否跳过签名验证。
     * 仅处理配置范围内需要应用认证的路径。
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = resolveRequestPath(request);

        // 非开放接口不参与应用签名认证
        if (!evaConfig.getAuth().matchOpenApiPath(path)) {
            return true;
        }

        return path.startsWith("/actuator/health")
                || path.startsWith("/actuator/prometheus")
                || path.startsWith("/actuator/info")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/doc.html")
                || path.startsWith("/webjars")
                || path.equals("/favicon.ico");
    }

    /**
     * 获取去除 context-path 后的请求路径。
     * 从请求地址剔除应用上下文，统一签名和授权依据。
     */
    private String resolveRequestPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();

        // 优先使用容器提供的应用内接口路径
        if (servletPath != null && !servletPath.isBlank()) {
            return servletPath;
        }
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();

        // 仅剥离真实上下文路径段，防止/api错误匹配/apix等相似前缀。
        if (null != contextPath && !contextPath.isBlank() && null != requestUri
                && (requestUri.equals(contextPath) || requestUri.startsWith(contextPath + "/"))) {
            return requestUri.substring(contextPath.length());
        }
        return requestUri;
    }
}

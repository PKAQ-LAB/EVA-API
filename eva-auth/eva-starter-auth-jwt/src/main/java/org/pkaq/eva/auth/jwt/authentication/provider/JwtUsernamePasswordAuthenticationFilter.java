package org.pkaq.eva.auth.jwt.authentication.provider;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.audit.consts.LoginAuditConsts;
import org.pkaq.eva.auth.authentication.provider.TenantLoginAuthenticationToken;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 重新实现用户登录逻辑
 *
 * @author PKAQ
 */
public class JwtUsernamePasswordAuthenticationFilter extends UsernamePasswordAuthenticationFilter {

    // 访问地址
    private final String url;

    // 认证请求调度器
    private final AuthenticationManager authenticationManager;

    // 认证成功处理器
    private final AuthenticationSuccessHandler successHandler;

    // 认证失败处理器
    private final AuthenticationFailureHandler failureHandler;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    /**
     * 初始化登录请求处理器。
     * 绑定认证管理器与登录处理所需的请求匹配规则。
     */
    public JwtUsernamePasswordAuthenticationFilter(String url,
                                                   AuthenticationManager authenticationManager,
                                                   AuthenticationSuccessHandler successHandler,
                                                   AuthenticationFailureHandler failureHandler,
                                                   EvaConfig evaConfig,
                                                   ITenantIdentityResolver tenantLoginResolver) {
        this.url = url;
        this.authenticationManager = authenticationManager;
        this.successHandler = successHandler;
        this.failureHandler = failureHandler;
        this.evaConfig = evaConfig;
        this.tenantLoginResolver = tenantLoginResolver;
        setAuthenticationSuccessHandler(successHandler);
        setAuthenticationFailureHandler(failureHandler);
    }

    /**
     * 接收并解析用户登陆信息  /login,
     * 为已验证的用户返回一个已填充的身份验证令牌，表示成功的身份验证
     * 返回null，表明身份验证过程仍在进行中。在返回之前，实现应该执行完成该过程所需的任何额外工作。
     * 如果身份验证过程失败，就抛出一个AuthenticationException
     *
     * @param request  从中提取参数并执行身份验证
     * @param response 如果实现必须作为多级身份验证过程的一部分(比如OpenID)进行重定向，则可能需要响应
     * @return 身份验证的用户令牌，如果身份验证不完整，则为null。
     * @throws AuthenticationException
     */
    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response) throws AuthenticationException {

        String params = null;
        try {
            params = request.getReader().lines().collect(Collectors.joining());
        } catch (IOException e) {
            throw new BizException(CommonCodes.SERVER_ERROR);
        }
        Map<String, String> param = JsonUtil.parse(params, Map.class);

        assert param != null;

        // 禁止客户端直接指定登录数据库命名空间
        if (param.containsKey("schemaName")) {
            throw new BadCredentialsException("禁止客户端指定schemaName");
        }
        String username = param.get("account");
        String password = param.get("password");
        TenantLoginIdentity tenantIdentity = new TenantLoginIdentity(0L, 0L);

        // 分库登录按可信租户编码解析目标库
        if (evaConfig.getTenant().isSchemaMode()) {
            try {
                tenantIdentity = tenantLoginResolver.resolveCode(param.get("tenantCode"));
            } catch (RuntimeException exception) {
                throw new BadCredentialsException("租户不可用", exception);
            }
        }
        request.setAttribute(LoginAuditConsts.LOGIN_ACCOUNT_ATTRIBUTE, username);
        request.setAttribute(LoginAuditConsts.LOGIN_TENANT_ID_ATTRIBUTE, tenantIdentity.tenantId());

        Collection<GrantedAuthority> authorities = new ArrayList<>();
        UsernamePasswordAuthenticationToken authenticationToken = evaConfig.getTenant().isSchemaMode()
                ? new TenantLoginAuthenticationToken(username, password, tenantIdentity.tenantId(), authorities)
                : new UsernamePasswordAuthenticationToken(username, password, authorities);

        return this.authenticationManager.authenticate(authenticationToken);
    }


    /**
     * 识别登录请求。
     * 依据请求方法和浏览器或原生登录路径决定是否受理。
     */
    @Override
    protected boolean requiresAuthentication(HttpServletRequest request, HttpServletResponse response) {
        // 手动实现路径和方法匹配逻辑（等价于 AntPathRequestMatcher）
        return "POST".equalsIgnoreCase(request.getMethod())
                && (request.getRequestURI().equals(url)
                        || request.getRequestURI().equals(request.getContextPath() + "/auth/native/login"));
    }

    /**
     * 分派登录成功处理。
     * 依据终端通道交付认证结果，避免浏览器和原生凭据混用。
     */
    @Override
    protected void successfulAuthentication(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
                                            Authentication authResult) throws IOException, ServletException {
        successHandler.onAuthenticationSuccess(request, response, authResult);
    }

    /**
     * 分派登录失败处理。
     * 将认证异常交给统一失败处理器记录并响应。
     */
    @Override
    protected void unsuccessfulAuthentication(HttpServletRequest request, HttpServletResponse response,
                                              AuthenticationException failed) throws IOException, ServletException {
        SecurityContextHolder.clearContext();
        failureHandler.onAuthenticationFailure(request, response, failed);
    }
}

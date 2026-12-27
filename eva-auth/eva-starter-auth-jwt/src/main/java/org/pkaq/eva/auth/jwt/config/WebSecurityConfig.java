package org.pkaq.eva.auth.jwt.config;

import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.filter.JwtAuthFilter;
import org.pkaq.eva.auth.jwt.authentication.provider.JwtUsernamePasswordAuthenticationFilter;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.web.servlet.PathRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * @author PKAQ
 * 1.必须保证prePostEnabled开启 否则@PreAuthorize("hasRole('ROLE_ADMIN')")无效
 * 2.启用EnableConfigurationProperties以使ConfigurationProperties生效
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity()
public class WebSecurityConfig {

    // EVA 应用配置
    private final AuthConfig evaConfig;

    // 登录成功响应处理器
    private final UrlAuthenticationSuccessHandler urlAuthenticationSuccessHandler;

    // 登录失败响应处理器
    private final UrlAuthenticationFailureHandler urlAuthenticationFailureHandler;

    // 退出登录响应处理器
    private final UrlLogoutSuccessHandler urlLogoutSuccessHandler;

    // 已认证用户访问被拒绝时的处理器
    private final UrlAccessDeniedHandler urlAccessDeniedHandler;

    // 未认证访问的响应处理器
    private final UnauthorizedHandler unauthorizedHandler;

    // 认证管理器配置
    private final AuthenticationConfiguration authenticationConfiguration;

    // JWT 访问令牌认证过滤器
    private final JwtAuthFilter jwtAuthFilter;

    // 开放接口应用签名认证过滤器
    private final AppKeyAuthenticationFilter appKeyAuthenticationFilter;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;

    // JWT 保护路径配置
    private final JwtAccessProperties jwtAccess;

    // JWT 签发配置
    private final Jwt jwt;

    // 应用部署的上下文路径
    @Value("${server.servlet.context-path:/}")
    private String contextPath;

    /**
     * 跨域配置
     * 声明允许的来源、请求方法和可读取的响应头。
     *
     * @return
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        boolean hasCreditUrl = !CollectionUtils.isEmpty(jwt.getCreditUrl());

        // 拒绝允许携带凭据的无效跨域来源
        if (hasCreditUrl && jwt.getCreditUrl().stream().anyMatch(value -> value == null
                || value.equals("null") || value.contains("*"))) {
            throw new IllegalStateException("认证跨域来源须逐项填写具体的受信任来源");
        }
        configuration.setAllowedOrigins(hasCreditUrl ? jwt.getCreditUrl() : List.of("*"));
        configuration.setAllowCredentials(hasCreditUrl);
        configuration.setAllowedMethods(Arrays.asList("PUT", "DELETE", "GET", "POST", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setMaxAge(1800L);
        configuration.setExposedHeaders(Arrays.asList("Access-Control-Allow-Headers",
                "Access-Control-Allow-Methods",
                "Access-Control-Expose-Headers",
                "Access-Control-Allow-Origin",
                "Access-Control-Max-Age",
                "authorization",
                "X-EVA-Auth-Rejected",
                "xsrf-token",
                "content-type",
                "X-Frame-Options",
                "Authorization",
                "ETag", "X-EVA-Version"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * 组装安全过滤链。
     * 根据已启用能力配置登录、退出、接口保护及异常处理。
     */
    @Bean
    public SecurityFilterChain httpSecurityConfigure(HttpSecurity httpSecurity) {

        httpSecurity.cors(Customizer.withDefaults())
                // 浏览器写请求必须使用不可由跨站表单设置的请求头，跨域来源由前置 CorsFilter 精确校验。
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(BrowserRequestGuard::missingBrowserHeader))
                .addFilterBefore(new BrowserRequestGuard(), org.springframework.security.web.csrf.CsrfFilter.class)
                .headers(header -> {
                    //允许加载iframe内容 X-Frame-Options
                    header.frameOptions(frame -> frame.sameOrigin());
                    header.cacheControl(Customizer.withDefaults());
                    // 适配IE
                    header.addHeaderWriter(new StaticHeadersWriter("P3P",
                            "CP='CAO IDC DSP COR ADM DEVi TAIi PSA PSD IVAi IVDi CONi HIS OUR IND CNT'"));
                    header.xssProtection(Customizer.withDefaults());
                })
                // 基于token，不需要session
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(Customizer.withDefaults());

        // 认证关闭后禁止认证入口，显式开放路径之外一律拒绝。
        if (!evaConfig.getAuth().isAuthenticationEnabled()) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers("/auth/**").denyAll());
        }

        // 注册入口优先于匿名通配符，只有有效开启的POST才能公开访问。
        if (RegistrationPolicy.isEnabled(evaConfig, jwtAccess)) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.POST, "/auth/register")
                    .permitAll());
        }
        httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers("/auth/register").denyAll());

        // 令牌认证启用时注册对应的安全规则
        if (jwtAccess.active(evaConfig.getAuth())) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.GET, "/auth/session").authenticated()
                    .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/native/login", "/auth/getAlpha").permitAll()
                    .requestMatchers("/auth/login", "/auth/native/login", "/auth/session", "/auth/getAlpha", "/auth/logout").denyAll());
        } else {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers("/auth/login", "/auth/native/login",
                    "/auth/session", "/auth/getAlpha", "/auth/logout").denyAll());
        }

        // 允许匿名访问的url
        String[] anonymousPaths = evaConfig.getAuth().getAnonymous();

        // 配置了匿名入口时单独声明放行范围
        if (anonymousPaths != null && anonymousPaths.length > 0) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(anonymousPaths).permitAll());
        }

        httpSecurity.authorizeHttpRequests(auth -> {
            // 认证开启后其余请求必须具备登录身份
            if (evaConfig.getAuth().isAuthenticationEnabled()) {
                auth.anyRequest().authenticated();
            } else {
                auth.anyRequest().denyAll();
            }
        });

        // 令牌模式注册专用的退出处理器
        if (jwtAccess.active(evaConfig.getAuth())) {
            httpSecurity.logout(logout -> logout.logoutRequestMatcher(request -> "POST".equals(request.getMethod())
                    && request.getRequestURI().equals(request.getContextPath() + "/auth/logout"))
                    .logoutSuccessHandler(urlLogoutSuccessHandler));
        } else {
            httpSecurity.logout(AbstractHttpConfigurer::disable);
        }

        httpSecurity.exceptionHandling(ex ->
                ex.authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(urlAccessDeniedHandler));

        // 开放接口启用时安装应用签名认证过滤器
        if (evaConfig.getAuth().isOpenApiEnabled()) {
            httpSecurity.addFilterBefore(appKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }

        // 令牌认证启用时接入请求过滤链
        if (jwtAccess.active(evaConfig.getAuth())) {
            httpSecurity
                    .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                    .addFilterBefore(new JwtUsernamePasswordAuthenticationFilter(("/".equals(contextPath) ? "" : contextPath) + "/auth/login",
                                    authenticationConfiguration.getAuthenticationManager(),
                                    urlAuthenticationSuccessHandler,
                                    urlAuthenticationFailureHandler,
                                    evaConfig,
                                    tenantLoginResolver),
                            UsernamePasswordAuthenticationFilter.class);
        }

//            @Secured( value={"ROLE_ANONYMOUS"})
        httpSecurity.anonymous(anonymous -> anonymous.authorities("ROLE_ANONYMOUS"));

        return httpSecurity.build();
    }

//    @Bean
//    SecurityFilterChain decisionConfig(HttpSecurity http) throws Exception {
//        http
//                .authorizeHttpRequests((authorize) -> authorize
//                        .anyRequest().access(urlAccessDecisionManager)
//        );
////        http.authorizeHttpRequests().anyRequest().access(urlAccessDecisionManager);
//
//        return http.build();
//    }
    /**
     * 禁止 JwtAuthFilter 被Spring Boot自动注册为Servlet Filter
     * 避免容器和安全过滤链重复执行同一认证逻辑。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /**
     * 禁止 AppKeyAuthenticationFilter 被Spring Boot自动注册为Servlet Filter
     * 保持签名校验只在预定的安全链位置执行。
     */
    @Bean
    public FilterRegistrationBean<AppKeyAuthenticationFilter> appKeyAuthenticationFilterRegistration(
            AppKeyAuthenticationFilter filter) {
        FilterRegistrationBean<AppKeyAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /**
     * 忽略静态资源
     * 指定无需业务身份认证的静态资源路径。
     */
    @Bean
    public WebSecurityCustomizer webSecurityConfigure() {
        return web -> {
            var staticPath = new String[]{
                    "/",
                    "/static/**",
                    "/*.html",
                    "/*.xls",
                    "/*.xlsx",
                    "/*.doc",
                    "/*.docx",
                    "/*.pdf",
                    "/favicon.ico",
                    "/*/*.html",
                    "/*/*.css",
                    "/*/*.js",
                    "/*/swagger-resources/**",
                    "/*/api-docs/**"
            };

            String[] paths = staticPath;

            // 将配置中的静态资源路径合并到忽略列表
            if (null != evaConfig.getAuth().getWebstatic()) {
                paths = StringUtils.concatenateStringArrays(evaConfig.getAuth().getWebstatic(), staticPath);
            }

            web.ignoring()
                    // allow anonymous resource requests
                    .requestMatchers(HttpMethod.GET, paths)
                    .requestMatchers(PathRequest.toStaticResources().atCommonLocations());
        };
    }
}

package org.pkaq.eva.auth.session.config;

import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.session.authentication.filter.UserSessionFilter;
import org.pkaq.eva.auth.session.authentication.provider.LoginRequestFilter;
import org.pkaq.eva.auth.session.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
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

    // 已认证用户访问被拒绝时的处理器
    private final UrlAccessDeniedHandler urlAccessDeniedHandler;

    // 未认证访问的响应处理器
    private final UnauthorizedHandler unauthorizedHandler;

    // 认证管理器配置
    private final AuthenticationConfiguration authenticationConfiguration;

    // 用户会话认证过滤器
    private final UserSessionFilter userSessionFilter;

    // 开放接口应用签名认证过滤器
    private final AppKeyAuthenticationFilter appKeyAuthenticationFilter;

    // 登录租户身份解析器
    private final ITenantIdentityResolver tenantLoginResolver;


    /**
     * 跨域配置
     * 声明允许的来源、请求方法和可读取的响应头。
     *
     * @return
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        boolean hasCreditUrl = !CollectionUtils.isEmpty(evaConfig.getAuth().getSession().getTrustedOrigins());
        configuration.setAllowedOrigins(hasCreditUrl ? evaConfig.getAuth().getSession().getTrustedOrigins() : List.of());
        configuration.setAllowCredentials(hasCreditUrl);
        configuration.setAllowedMethods(Arrays.asList("PUT", "DELETE", "GET", "POST", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setMaxAge(1800L);
        configuration.setExposedHeaders(List.of("ETag", "X-EVA-Version"));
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
                // Cookie 通道在会话过滤器校验来源和自定义标头；签名 OpenAPI 有独立边界。
                .csrf(AbstractHttpConfigurer::disable)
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
        if (RegistrationPolicy.isEnabled(evaConfig)) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.POST, "/auth/register")
                    .permitAll());
        }
        httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers("/auth/register").denyAll());

        // 精确会话管理路径优先于外部配置的匿名通配符。
        if (evaConfig.getAuth().isSessionEnabled()) {
            // POST 退出由控制器校验并撤销当前设备会话。
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.POST, "/auth/logout").permitAll()
                    .requestMatchers("/auth/session", "/auth/rotate").authenticated()
                    .requestMatchers("/auth/logout").denyAll());
        } else {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers("/auth/session", "/auth/rotate",
                    "/auth/logout", "/auth/login", "/auth/native/login").denyAll());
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

        // 退出由经过同一身份、来源和渠道校验的 POST 控制器处理。
        httpSecurity.logout(AbstractHttpConfigurer::disable);

        httpSecurity.exceptionHandling(ex ->
                ex.authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(urlAccessDeniedHandler));

        // 开放接口启用时安装应用签名认证过滤器
        if (evaConfig.getAuth().isOpenApiEnabled()) {
            httpSecurity.addFilterBefore(appKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }

        // 会话启用后才将身份恢复过滤器加入安全链
        if (evaConfig.getAuth().isSessionEnabled()) {
            httpSecurity
                    .addFilterBefore(userSessionFilter, org.springframework.security.web.authentication.logout.LogoutFilter.class)
                    .addFilterBefore(new LoginRequestFilter("/auth/login",
                                    authenticationConfiguration.getAuthenticationManager(),
                                    urlAuthenticationSuccessHandler,
                                    urlAuthenticationFailureHandler,
                                    evaConfig,
                                    tenantLoginResolver),
                            UsernamePasswordAuthenticationFilter.class);
        }

        httpSecurity.anonymous(anonymous -> anonymous.authorities("ROLE_ANONYMOUS"));

        return httpSecurity.build();
    }

    /**
     * 禁止 UserSessionFilter 被Spring Boot自动注册为Servlet Filter
     * 防止一次请求在容器和安全链重复读取会话。
     */
    @Bean
    public FilterRegistrationBean<UserSessionFilter> userSessionFilterRegistration(UserSessionFilter filter) {
        FilterRegistrationBean<UserSessionFilter> registration = new FilterRegistrationBean<>(filter);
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

package org.pkaq.core.auth.config;

import org.pkaq.core.properties.Jwt;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.core.auth.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.core.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.core.auth.authentication.filter.JwtAuthFilter;
import org.pkaq.core.auth.authentication.provider.JwtUsernamePasswordAuthenticationFilter;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.util.ArrayUtils;
import org.pkaq.core.util.CollUtils;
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
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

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

    private final EvaConfig evaConfig;
    private final UrlAuthenticationSuccessHandler urlAuthenticationSuccessHandler;
    private final UrlAuthenticationFailureHandler urlAuthenticationFailureHandler;
    private final UrlLogoutSuccessHandler urlLogoutSuccessHandler;
    private final UrlAccessDeniedHandler urlAccessDeniedHandler;
    private final UnauthorizedHandler unauthorizedHandler;
    private final AuthenticationConfiguration authenticationConfiguration;
    private final JwtAuthFilter jwtAuthFilter;
    private final AppKeyAuthenticationFilter appKeyAuthenticationFilter;
    private final ITenantIdentityResolver tenantLoginResolver;
    private final JwtAccessProperties jwtAccess;
    private final Jwt jwt;

    @Value("${server.servlet.context-path:/}")
    private String contextPath;

    /**
     * 跨域配置
     *
     * @return
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        boolean hasCreditUrl = !CollUtils.isEmpty(jwt.getCreditUrl());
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
        if (anonymousPaths != null && anonymousPaths.length > 0) {
            httpSecurity.authorizeHttpRequests(auth -> auth.requestMatchers(anonymousPaths).permitAll());
        }

        httpSecurity.authorizeHttpRequests(auth -> {
            if (evaConfig.getAuth().isAuthenticationEnabled()) {
                auth.anyRequest().authenticated();
            } else {
                auth.anyRequest().denyAll();
            }
        });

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

        if (evaConfig.getAuth().isOpenApiEnabled()) {
            httpSecurity.addFilterBefore(appKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }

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
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /**
     * 禁止 AppKeyAuthenticationFilter 被Spring Boot自动注册为Servlet Filter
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
            if (null != evaConfig.getAuth().getWebstatic()) {
                paths = ArrayUtils.addAll(evaConfig.getAuth().getWebstatic(), staticPath);
            }

            web.ignoring()
                    // allow anonymous resource requests
                    .requestMatchers(HttpMethod.GET, paths)
                    .requestMatchers(PathRequest.toStaticResources().atCommonLocations());
        };
    }
}

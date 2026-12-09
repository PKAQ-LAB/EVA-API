package org.pkaq.core.auth.config;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.core.auth.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.core.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.core.auth.authentication.filter.UserSessionFilter;
import org.pkaq.core.auth.authentication.provider.LoginRequestFilter;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.util.ArrayUtils;
import org.pkaq.core.util.CollUtils;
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
    private final UrlAccessDeniedHandler urlAccessDeniedHandler;
    private final UnauthorizedHandler unauthorizedHandler;
    private final AuthenticationConfiguration authenticationConfiguration;
    private final UserSessionFilter userSessionFilter;
    private final AppKeyAuthenticationFilter appKeyAuthenticationFilter;
    private final ITenantIdentityResolver tenantLoginResolver;


    /**
     * 跨域配置
     *
     * @return
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        boolean hasCreditUrl = !CollUtils.isEmpty(evaConfig.getAuth().getSession().getTrustedOrigins());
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

        // 退出由经过同一身份、来源和渠道校验的 POST 控制器处理。
        httpSecurity.logout(AbstractHttpConfigurer::disable);

        httpSecurity.exceptionHandling(ex ->
                ex.authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(urlAccessDeniedHandler));

        if (evaConfig.getAuth().isOpenApiEnabled()) {
            httpSecurity.addFilterBefore(appKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }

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
     */
    @Bean
    public FilterRegistrationBean<UserSessionFilter> userSessionFilterRegistration(UserSessionFilter filter) {
        FilterRegistrationBean<UserSessionFilter> registration = new FilterRegistrationBean<>(filter);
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

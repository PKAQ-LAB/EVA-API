package org.pkaq.autoconfigure;

import org.pkaq.core.auth.adapter.mybatis.audit.service.LoginLogService;
import org.pkaq.core.auth.adapter.redis.RedisSessionStore;
import org.pkaq.core.auth.audit.ctrl.LoginLogCtrl;
import org.pkaq.core.auth.audit.ctrl.OnlineUserCtrl;
import org.pkaq.core.auth.audit.service.OnlineUserService;
import org.pkaq.core.auth.authentication.ctrl.TokenCtrl;
import org.pkaq.core.auth.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.core.auth.authentication.filter.JwtAuthFilter;
import org.pkaq.core.auth.authentication.service.AccountRegistrationService;
import org.pkaq.core.auth.authentication.service.JwtUserDetailsService;
import org.pkaq.core.auth.config.JwtConfiguration;
import org.pkaq.core.auth.config.WebSecurityConfig;
import org.pkaq.core.auth.event.UserOfflineListener;
import org.pkaq.core.auth.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.core.auth.util.CacheTokenUtil;
import org.pkaq.core.jwt.JwtUtil;
import org.pkaq.web.core.utils.TokenUtils;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册令牌登录及安全过滤链。
 * 由 eva-auth-jwt 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        AccountRegistrationService.class, AppKeyAuthenticationFilter.class, CacheTokenUtil.class, JwtAuthFilter.class,
        JwtConfiguration.class, JwtUserDetailsService.class, JwtUtil.class, LoginLogCtrl.class, LoginLogService.class,
        OnlineUserCtrl.class, OnlineUserService.class, RedisSessionStore.class, TokenCtrl.class, TokenUtils.class,
        UnauthorizedHandler.class, UrlAuthenticationFailureHandler.class, UrlAuthenticationSuccessHandler.class,
        UrlLogoutSuccessHandler.class, UserOfflineListener.class, WebSecurityConfig.class
})
public class EvaJwtAutoConfiguration {
}

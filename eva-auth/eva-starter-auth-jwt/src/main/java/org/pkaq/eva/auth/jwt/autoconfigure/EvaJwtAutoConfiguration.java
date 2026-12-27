package org.pkaq.eva.auth.jwt.autoconfigure;

import org.pkaq.eva.auth.jwt.adapter.audit.service.LoginLogService;
import org.pkaq.eva.auth.jwt.adapter.redis.RedisSessionStore;
import org.pkaq.eva.auth.jwt.audit.ctrl.LoginLogCtrl;
import org.pkaq.eva.auth.jwt.audit.ctrl.OnlineUserCtrl;
import org.pkaq.eva.auth.jwt.audit.service.OnlineUserService;
import org.pkaq.eva.auth.jwt.authentication.ctrl.TokenCtrl;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.filter.JwtAuthFilter;
import org.pkaq.eva.auth.jwt.authentication.service.AccountRegistrationService;
import org.pkaq.eva.auth.jwt.authentication.service.JwtUserDetailsService;
import org.pkaq.eva.auth.jwt.config.JwtConfiguration;
import org.pkaq.eva.auth.jwt.config.WebSecurityConfig;
import org.pkaq.eva.auth.jwt.event.UserOfflineListener;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册令牌登录及安全过滤链。
 * 由 eva-starter-auth-jwt 声明本模块入口，宿主无需扫描框架包。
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

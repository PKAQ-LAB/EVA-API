package org.pkaq.autoconfigure;

import org.pkaq.core.auth.adapter.mybatis.audit.service.LoginLogService;
import org.pkaq.core.auth.adapter.redis.RedisSessionStore;
import org.pkaq.core.auth.audit.ctrl.LoginLogCtrl;
import org.pkaq.core.auth.audit.ctrl.OnlineUserCtrl;
import org.pkaq.core.auth.audit.service.OnlineUserService;
import org.pkaq.core.auth.authentication.ctrl.SessionCtrl;
import org.pkaq.core.auth.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.core.auth.authentication.filter.UserSessionFilter;
import org.pkaq.core.auth.authentication.service.AccountDetailsService;
import org.pkaq.core.auth.authentication.service.AccountRegistrationService;
import org.pkaq.core.auth.config.SessionConfigurationValidator;
import org.pkaq.core.auth.config.WebSecurityConfig;
import org.pkaq.core.auth.event.UserOfflineListener;
import org.pkaq.core.auth.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.core.auth.session.SessionTransport;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册会话登录及安全过滤链。
 * 由 eva-auth-session 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({
        AccountDetailsService.class, AccountRegistrationService.class, AppKeyAuthenticationFilter.class,
        LoginLogCtrl.class, LoginLogService.class, OnlineUserCtrl.class, OnlineUserService.class,
        RedisSessionStore.class, SessionConfigurationValidator.class, SessionCtrl.class, SessionTransport.class,
        UnauthorizedHandler.class, UrlAuthenticationFailureHandler.class, UrlAuthenticationSuccessHandler.class,
        UserOfflineListener.class, UserSessionFilter.class, WebSecurityConfig.class
})
public class EvaSessionAutoConfiguration {
}

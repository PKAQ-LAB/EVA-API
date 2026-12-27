package org.pkaq.eva.auth.session.autoconfigure;

import org.pkaq.eva.auth.session.adapter.audit.service.LoginLogService;
import org.pkaq.eva.auth.session.adapter.redis.RedisSessionStore;
import org.pkaq.eva.auth.session.audit.ctrl.LoginLogCtrl;
import org.pkaq.eva.auth.session.audit.ctrl.OnlineUserCtrl;
import org.pkaq.eva.auth.session.audit.service.OnlineUserService;
import org.pkaq.eva.auth.session.authentication.ctrl.SessionCtrl;
import org.pkaq.eva.auth.session.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.session.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.session.authentication.filter.UserSessionFilter;
import org.pkaq.eva.auth.session.authentication.service.AccountDetailsService;
import org.pkaq.eva.auth.session.authentication.service.AccountRegistrationService;
import org.pkaq.eva.auth.session.config.SessionConfigurationValidator;
import org.pkaq.eva.auth.session.config.WebSecurityConfig;
import org.pkaq.eva.auth.session.event.UserOfflineListener;
import org.pkaq.eva.auth.session.model.SessionTransport;
import org.pkaq.eva.auth.session.openapi.filter.AppKeyAuthenticationFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * 注册会话登录及安全过滤链。
 * 由 eva-starter-auth-session 声明本模块入口，宿主无需扫描框架包。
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

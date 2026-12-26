package org.pkaq.core.auth.session;

import org.pkaq.core.advice.CommonResponseAdvice;
import org.pkaq.core.advice.ExceptionAdvice;
import org.pkaq.core.auth.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.core.auth.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.core.auth.authentication.filter.UserSessionFilter;
import org.pkaq.core.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.core.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.core.auth.config.WebSecurityConfig;
import org.pkaq.core.auth.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionKey;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.core.auth.session.SessionTransport;
import org.pkaq.core.auth.spi.IAccountProfileQuery;
import org.pkaq.core.auth.spi.IAccountQuery;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.core.auth.spi.IResourcePermissionQuery;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.auth.spi.ITenantIdentityResolver;
import org.pkaq.core.auth.spi.model.AccountSnapshot;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.i18n.I18NHelper;
import org.pkaq.core.properties.AuthConfig;
import org.pkaq.sys.dict.service.DictService;
import org.pkaq.sys.dict.service.DictSyncHttpTest;
import org.pkaq.sys.module.service.AuthorizedMenuService;
import org.pkaq.sys.user.ctrl.AuthCtrl;
import org.pkaq.sys.user.service.UserService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SessionDictSyncHttpTest extends DictSyncHttpTest {
    @Override
    protected Class<?> beanConfiguration() {
        return Beans.class;
    }

    @Override
    protected void authenticate(AnnotationConfigWebApplicationContext context) {
        var key = SessionKey.create();
        var user = new LoginUserInfoVo();
        user.setAccount("synthetic");
        var record = new SessionRecord("device", 0L, 7L, 0L, 0L, new SessionRecord.Profile(user, null),
                1, 1, 1, 2, 2, 2, 1);
        when(context.getBean(SessionTransport.class).read(any()))
                .thenReturn(new SessionTransport.Input("web", key, true));
        var sessions = context.getBean(IAuthSessionStore.class);
        var active = new SessionDecision("read", record, null);
        when(sessions.read(key, "web")).thenReturn(active);
        when(sessions.touch(key, "web")).thenReturn(active);
        AccountSnapshot account = new AccountSnapshot();
        account.setFrozen(FrozenEnumm.UN_FROZEN);
        account.setPermVer(0L);
        when(context.getBean(IAccountQuery.class).getAccountState(7L)).thenReturn(account);
    }

    /** 只装配真实HTTP链，外部认证数据与字典服务使用本机替身。 */
    @TestConfiguration
    @org.springframework.context.annotation.Profile("dict-sync-test")
    @EnableWebMvc
    @Import({WebSecurityConfig.class, AuthCtrl.class, CommonResponseAdvice.class, ExceptionAdvice.class})
    static class Beans {
        @Bean AuthConfig evaConfig() {
            AuthConfig config = new AuthConfig();
            config.getAuth().getSession().setTrustedOrigins(java.util.List.of("https://example.test"));
            var openApi = new org.pkaq.core.properties.Auth.OpenApi();
            openApi.setEnabled(false);
            config.getAuth().setOpenApi(openApi);
            config.getAuth().setAnonymous(new String[0]);
            config.getAuth().setPermit(new String[]{"/auth/**"});
            config.getResourcePermission().setEnable(false);
            config.getDataPermission().setEnable(false);
            return config;
        }
        @Bean I18NHelper i18nHelper() { return new I18NHelper(new StaticMessageSource()); }
        @Bean DispatcherServletPath dispatcherServletPath() { return () -> "/"; }
        @Bean AuthenticationManager authenticationManager() { return mock(AuthenticationManager.class); }
        @Bean SessionTransport transport() {
            var transport = mock(SessionTransport.class);
            when(transport.read(any())).thenReturn(new SessionTransport.Input("web", null, false));
            when(transport.trustedWrite(any())).thenReturn(true);
            return transport;
        }
        @Bean IAuthSessionStore sessions() { return mock(IAuthSessionStore.class); }
        @Bean IAccountQuery accountQuery() { return mock(IAccountQuery.class); }
        @Bean ITenantIdentityResolver tenantResolver() { return mock(ITenantIdentityResolver.class); }
        @Bean ITenantAuthRouter tenantRouter() { return mock(ITenantAuthRouter.class); }
        @Bean AppKeyAuthenticationFilter appKeyFilter() { return mock(AppKeyAuthenticationFilter.class); }
        @Bean UrlAuthenticationSuccessHandler successHandler() { return mock(UrlAuthenticationSuccessHandler.class); }
        @Bean UrlAuthenticationFailureHandler failureHandler() { return mock(UrlAuthenticationFailureHandler.class); }
        @Bean UrlAccessDeniedHandler deniedHandler() { return new UrlAccessDeniedHandler(); }
        @Bean UnauthorizedHandler unauthorizedHandler() { return new UnauthorizedHandler(); }
        @Bean DictService dictService() { return mock(DictService.class); }
        @Bean org.pkaq.sys.dict.mapper.DictMapper dictMapper() {
            return mock(org.pkaq.sys.dict.mapper.DictMapper.class);
        }
        @Bean UserService userService() { return mock(UserService.class); }
        @Bean org.pkaq.sys.user.mapper.UserMapper userMapper() {
            return mock(org.pkaq.sys.user.mapper.UserMapper.class);
        }
        @Bean AuthorizedMenuService menuService() { return mock(AuthorizedMenuService.class); }
        @Bean UserSessionFilter userSessionFilter() {
            return new UserSessionFilter(evaConfig(), sessions(), transport(), accountQuery(),
                    new ResourceAuthorizationService(evaConfig(), mock(IResourcePermissionQuery.class)),
                    tenantResolver(), tenantRouter(), new AuthPermissionContextService(evaConfig(),
                    mock(IPermissionSnapshotQuery.class), tenantRouter(), mock(IAccountProfileQuery.class)));
        }
    }
}

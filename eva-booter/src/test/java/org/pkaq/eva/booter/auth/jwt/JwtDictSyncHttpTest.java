package org.pkaq.eva.booter.auth.jwt;

import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UnauthorizedHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationFailureHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlAuthenticationSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.entrypoint.UrlLogoutSuccessHandler;
import org.pkaq.eva.auth.jwt.authentication.filter.JwtAuthFilter;
import org.pkaq.eva.auth.jwt.config.JwtAccessProperties;
import org.pkaq.eva.auth.jwt.config.WebSecurityConfig;
import org.pkaq.eva.auth.jwt.openapi.filter.AppKeyAuthenticationFilter;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.auth.jwt.util.TokenUtils;
import org.pkaq.eva.auth.properties.Auth;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.eva.auth.spi.IResourcePermissionQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.booter.sys.dict.service.DictSyncHttpTest;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.sys.dict.mapper.DictMapper;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.module.service.AuthorizedMenuService;
import org.pkaq.eva.sys.user.ctrl.AuthCtrl;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.pkaq.eva.sys.user.service.UserService;
import org.pkaq.eva.web.advice.CommonResponseAdvice;
import org.pkaq.eva.web.advice.ExceptionAdvice;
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

class JwtDictSyncHttpTest extends DictSyncHttpTest {
    @Override
    protected Class<?> beanConfiguration() {
        return Beans.class;
    }

    @Override
    protected void authenticate(AnnotationConfigWebApplicationContext context) {
        JwtUtil jwt = context.getBean(JwtUtil.class);
        when(context.getBean(TokenUtils.class).getToken(any())).thenReturn("synthetic-token");
        when(jwt.valid("synthetic-token")).thenReturn(true);
        when(jwt.isAccessToken("synthetic-token")).thenReturn(true);
        when(jwt.getSessionId("synthetic-token")).thenReturn("device");
        when(context.getBean(CacheTokenUtil.class).matchesChannelToken(0L, 7L, "device", "web", "synthetic-token", false))
                .thenReturn(true);
        when(jwt.getUid("synthetic-token")).thenReturn(7L);
        when(jwt.getAccount("synthetic-token")).thenReturn("synthetic");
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
            var openApi = new Auth.OpenApi();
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
        @Bean Jwt jwt() {
            Jwt properties = new Jwt();
            properties.setCreditUrl(java.util.List.of("https://example.test"));
            return properties;
        }
        @Bean JwtAccessProperties jwtAccessProperties() { return new JwtAccessProperties(); }
        @Bean JwtUtil jwtUtil() { return mock(JwtUtil.class); }
        @Bean CacheTokenUtil cacheTokenUtil() { return mock(CacheTokenUtil.class); }
        @Bean TokenUtils tokenUtils() { return mock(TokenUtils.class); }
        @Bean IAccountQuery accountQuery() { return mock(IAccountQuery.class); }
        @Bean ITenantIdentityResolver tenantResolver() { return mock(ITenantIdentityResolver.class); }
        @Bean ITenantAuthRouter tenantRouter() { return mock(ITenantAuthRouter.class); }
        @Bean AppKeyAuthenticationFilter appKeyFilter() { return mock(AppKeyAuthenticationFilter.class); }
        @Bean UrlAuthenticationSuccessHandler successHandler() { return mock(UrlAuthenticationSuccessHandler.class); }
        @Bean UrlAuthenticationFailureHandler failureHandler() { return mock(UrlAuthenticationFailureHandler.class); }
        @Bean UrlLogoutSuccessHandler logoutHandler() { return mock(UrlLogoutSuccessHandler.class); }
        @Bean UrlAccessDeniedHandler deniedHandler() { return new UrlAccessDeniedHandler(); }
        @Bean UnauthorizedHandler unauthorizedHandler() { return new UnauthorizedHandler(); }
        @Bean DictService dictService() { return mock(DictService.class); }
        @Bean DictMapper dictMapper() {
            return mock(DictMapper.class);
        }
        @Bean UserService userService() { return mock(UserService.class); }
        @Bean UserMapper userMapper() {
            return mock(UserMapper.class);
        }
        @Bean AuthorizedMenuService menuService() { return mock(AuthorizedMenuService.class); }
        @Bean JwtAuthFilter jwtAuthFilter() {
            return new JwtAuthFilter(jwtUtil(), evaConfig(), cacheTokenUtil(), tokenUtils(), accountQuery(),
                    new ResourceAuthorizationService(evaConfig(), mock(IResourcePermissionQuery.class)),
                    tenantResolver(), tenantRouter(), new AuthPermissionContextService(evaConfig(),
                    mock(IPermissionSnapshotQuery.class), tenantRouter(), mock(IAccountProfileQuery.class)), jwtAccessProperties());
        }
    }
}

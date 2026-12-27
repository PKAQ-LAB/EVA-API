package org.pkaq.autoconfigure;

import org.pkaq.core.auth.adapter.mybatis.audit.service.LoginLogReadAccess;
import org.pkaq.core.auth.adapter.mybatis.audit.service.LoginLogStorage;
import org.pkaq.core.auth.adapter.mybatis.audit.service.OpenApiAuditAdministratorQuery;
import org.pkaq.core.auth.adapter.mybatis.audit.service.OpenApiAuditReadAccess;
import org.pkaq.core.auth.adapter.mybatis.audit.service.OpenApiCallLogService;
import org.pkaq.core.auth.adapter.mybatis.openapi.service.AppKeyService;
import org.pkaq.core.auth.adapter.mybatis.rbac.service.RoleResourceCacheService;
import org.pkaq.core.auth.adapter.mybatis.role.service.AuthRolePermissionService;
import org.pkaq.core.auth.adapter.mybatis.role.service.MybatisPermissionSnapshotQuery;
import org.pkaq.core.auth.adapter.mybatis.role.service.MybatisPostEligibilityQuery;
import org.pkaq.core.auth.adapter.mybatis.user.service.AuthUserService;
import org.pkaq.core.auth.adapter.mybatis.user.service.MybatisAccountProfileQuery;
import org.pkaq.core.auth.adapter.mybatis.user.service.MybatisAccountRegistration;
import org.pkaq.core.auth.adapter.tenant.TenantAuthRoutingService;
import org.pkaq.core.auth.adapter.tenant.TenantLoginResolver;
import org.pkaq.core.auth.audit.openapi.ctrl.OpenApiCallLogCtrl;
import org.pkaq.core.auth.authentication.ctrl.RegistrationCtrl;
import org.pkaq.core.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.core.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.core.auth.authorization.provider.DynamicSecurityMetadataSource;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.core.auth.config.AuthenticationManagerConfig;
import org.pkaq.core.auth.config.PasswordEncoderBean;
import org.pkaq.core.auth.event.ModuleResourceChangedListener;
import org.pkaq.core.auth.openapi.security.SignatureValidator;
import org.pkaq.core.properties.AccessAutoConfiguration;
import org.pkaq.core.properties.EvaPropertiesConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册共享认证、注册及授权。
 * 由 eva-auth-core 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration(before = AccessAutoConfiguration.class)
@Import({
        AppKeyService.class, AuthPermissionContextService.class, AuthRolePermissionService.class,
        AuthUserService.class, AuthenticationManagerConfig.class, DynamicSecurityMetadataSource.class,
        EvaPropertiesConfiguration.class, LoginAuthenticationProvider.class, LoginLogReadAccess.class,
        LoginLogStorage.class, ModuleResourceChangedListener.class, MybatisAccountProfileQuery.class,
        MybatisAccountRegistration.class, MybatisPermissionSnapshotQuery.class, MybatisPostEligibilityQuery.class,
        OpenApiAuditAdministratorQuery.class, OpenApiAuditReadAccess.class, OpenApiCallLogCtrl.class,
        OpenApiCallLogService.class, PasswordEncoderBean.class, RegistrationCtrl.class,
        ResourceAuthorizationService.class, RoleResourceCacheService.class, SignatureValidator.class,
        TenantAuthRoutingService.class, TenantLoginResolver.class, UrlAccessDeniedHandler.class
})
public class EvaAuthAutoConfiguration {
}

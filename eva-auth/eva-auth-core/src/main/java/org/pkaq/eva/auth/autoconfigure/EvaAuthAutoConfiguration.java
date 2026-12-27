package org.pkaq.eva.auth.autoconfigure;

import org.pkaq.eva.access.autoconfigure.AccessAutoConfiguration;
import org.pkaq.eva.auth.adapter.audit.service.LoginLogReadAccess;
import org.pkaq.eva.auth.adapter.audit.service.LoginLogStorage;
import org.pkaq.eva.auth.adapter.audit.service.OpenApiAuditAdministratorQuery;
import org.pkaq.eva.auth.adapter.audit.service.OpenApiAuditReadAccess;
import org.pkaq.eva.auth.adapter.audit.service.OpenApiCallLogService;
import org.pkaq.eva.auth.adapter.openapi.service.AppKeyService;
import org.pkaq.eva.auth.adapter.rbac.service.RoleResourceCacheService;
import org.pkaq.eva.auth.adapter.role.service.AuthRolePermissionService;
import org.pkaq.eva.auth.adapter.role.service.MybatisPermissionSnapshotQuery;
import org.pkaq.eva.auth.adapter.role.service.MybatisPostEligibilityQuery;
import org.pkaq.eva.auth.adapter.tenant.TenantAuthRoutingService;
import org.pkaq.eva.auth.adapter.tenant.TenantLoginResolver;
import org.pkaq.eva.auth.adapter.user.service.AuthUserService;
import org.pkaq.eva.auth.adapter.user.service.MybatisAccountProfileQuery;
import org.pkaq.eva.auth.adapter.user.service.MybatisAccountRegistration;
import org.pkaq.eva.auth.audit.openapi.ctrl.OpenApiCallLogCtrl;
import org.pkaq.eva.auth.authentication.ctrl.RegistrationCtrl;
import org.pkaq.eva.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.eva.auth.authorization.entrypoint.UrlAccessDeniedHandler;
import org.pkaq.eva.auth.authorization.provider.DynamicSecurityMetadataSource;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.eva.auth.config.AuthenticationManagerConfig;
import org.pkaq.eva.auth.config.PasswordEncoderBean;
import org.pkaq.eva.auth.event.ModuleResourceChangedListener;
import org.pkaq.eva.auth.openapi.security.SignatureValidator;
import org.pkaq.eva.auth.properties.EvaPropertiesConfiguration;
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

package org.pkaq.autoconfigure;

import org.pkaq.config.SysApiConfiguration;
import org.pkaq.sys.dict.cache.DictCacheHelper;
import org.pkaq.sys.dict.cache.DictInit;
import org.pkaq.sys.dict.convert.DictConvertImpl;
import org.pkaq.sys.dict.ctrl.DictCtrl;
import org.pkaq.sys.dict.service.DictService;
import org.pkaq.sys.log.biz.ctrl.BizLogCtrl;
import org.pkaq.sys.log.error.ctrl.ErrorCtrl;
import org.pkaq.sys.module.convert.ModuleConvertImpl;
import org.pkaq.sys.module.ctrl.ModuleCtrl;
import org.pkaq.sys.module.service.AuthorizedMenuService;
import org.pkaq.sys.module.service.ModuleService;
import org.pkaq.sys.notice.ctrl.NoticeCtrl;
import org.pkaq.sys.notice.service.NoticeService;
import org.pkaq.sys.organization.convert.OrganizationConvertImpl;
import org.pkaq.sys.organization.ctrl.OrganizationCtrl;
import org.pkaq.sys.organization.service.OrganizationService;
import org.pkaq.sys.platform.tenant.ctrl.PlatformTenantInspectCtrl;
import org.pkaq.sys.platform.tenant.ctrl.TenantCtrl;
import org.pkaq.sys.platform.tenant.ctrl.TenantPackageCtrl;
import org.pkaq.sys.post.convert.PostConvertImpl;
import org.pkaq.sys.post.ctrl.PostCtrl;
import org.pkaq.sys.post.service.PostService;
import org.pkaq.sys.post.service.UserPostRefSerivce;
import org.pkaq.sys.role.convert.RoleConvertImpl;
import org.pkaq.sys.role.ctrl.RoleCtrl;
import org.pkaq.sys.role.service.RoleService;
import org.pkaq.sys.role.service.UserRoleRefSerivce;
import org.pkaq.sys.tenant.convert.TenantConvertImpl;
import org.pkaq.sys.tenant.pkg.convert.TenantPackageConvertImpl;
import org.pkaq.sys.tenant.pkg.service.TenantPackageService;
import org.pkaq.sys.tenant.service.PlatformTenantInspectService;
import org.pkaq.sys.tenant.service.TenantLocalAdminService;
import org.pkaq.sys.tenant.service.TenantPrivateAccountService;
import org.pkaq.sys.tenant.service.TenantSchemaProvisioner;
import org.pkaq.sys.tenant.service.TenantService;
import org.pkaq.sys.user.convert.UserConvertImpl;
import org.pkaq.sys.user.ctrl.AuthCtrl;
import org.pkaq.sys.user.ctrl.UserCtrl;
import org.pkaq.sys.user.service.UserService;
import org.pkaq.sys.version.ClientVersionAdvice;
import org.pkaq.sys.version.ClientVersionStore;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * 注册系统管理服务、接口和字典初始化。
 * 由 eva-sys 声明本模块入口，宿主无需扫描框架包。
 */
@AutoConfiguration
@Import({
        AuthCtrl.class, AuthorizedMenuService.class, BizLogCtrl.class, ClientVersionAdvice.class,
        ClientVersionStore.class, DictCacheHelper.class, DictConvertImpl.class, DictCtrl.class, DictInit.class,
        DictService.class, ErrorCtrl.class, ModuleConvertImpl.class, ModuleCtrl.class, ModuleService.class,
        NoticeCtrl.class, NoticeService.class, OrganizationConvertImpl.class, OrganizationCtrl.class,
        OrganizationService.class, PlatformTenantInspectCtrl.class, PlatformTenantInspectService.class,
        PostConvertImpl.class, PostCtrl.class, PostService.class, RoleConvertImpl.class, RoleCtrl.class,
        RoleService.class, SysApiConfiguration.class, TenantConvertImpl.class, TenantCtrl.class,
        TenantLocalAdminService.class, TenantPackageConvertImpl.class, TenantPackageCtrl.class,
        TenantPackageService.class, TenantPrivateAccountService.class, TenantSchemaProvisioner.class,
        TenantService.class, UserConvertImpl.class, UserCtrl.class, UserPostRefSerivce.class,
        UserRoleRefSerivce.class, UserService.class
})
public class EvaSysAutoConfiguration {
}

package org.pkaq.eva.sys.autoconfigure;

import org.pkaq.eva.sys.config.SysApiConfiguration;
import org.pkaq.eva.sys.dict.cache.DictCacheHelper;
import org.pkaq.eva.sys.dict.cache.DictInit;
import org.pkaq.eva.sys.dict.convert.DictConvertImpl;
import org.pkaq.eva.sys.dict.ctrl.DictCtrl;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.log.biz.ctrl.BizLogCtrl;
import org.pkaq.eva.sys.log.error.ctrl.ErrorCtrl;
import org.pkaq.eva.sys.module.convert.ModuleConvertImpl;
import org.pkaq.eva.sys.module.ctrl.ModuleCtrl;
import org.pkaq.eva.sys.module.service.AuthorizedMenuService;
import org.pkaq.eva.sys.module.service.ModuleService;
import org.pkaq.eva.sys.notice.ctrl.NoticeCtrl;
import org.pkaq.eva.sys.notice.service.NoticeService;
import org.pkaq.eva.sys.organization.convert.OrganizationConvertImpl;
import org.pkaq.eva.sys.organization.ctrl.OrganizationCtrl;
import org.pkaq.eva.sys.organization.service.OrganizationService;
import org.pkaq.eva.sys.platform.tenant.ctrl.PlatformTenantInspectCtrl;
import org.pkaq.eva.sys.platform.tenant.ctrl.TenantCtrl;
import org.pkaq.eva.sys.platform.tenant.ctrl.TenantPackageCtrl;
import org.pkaq.eva.sys.post.convert.PostConvertImpl;
import org.pkaq.eva.sys.post.ctrl.PostCtrl;
import org.pkaq.eva.sys.post.service.PostService;
import org.pkaq.eva.sys.post.service.UserPostRefSerivce;
import org.pkaq.eva.sys.role.convert.RoleConvertImpl;
import org.pkaq.eva.sys.role.ctrl.RoleCtrl;
import org.pkaq.eva.sys.role.service.RoleService;
import org.pkaq.eva.sys.role.service.UserRoleRefSerivce;
import org.pkaq.eva.sys.tenant.convert.TenantConvertImpl;
import org.pkaq.eva.sys.tenant.pkg.convert.TenantPackageConvertImpl;
import org.pkaq.eva.sys.tenant.pkg.service.TenantPackageService;
import org.pkaq.eva.sys.tenant.service.PlatformTenantInspectService;
import org.pkaq.eva.sys.tenant.service.TenantLocalAdminService;
import org.pkaq.eva.sys.tenant.service.TenantPrivateAccountService;
import org.pkaq.eva.sys.tenant.service.TenantSchemaProvisioner;
import org.pkaq.eva.sys.tenant.service.TenantService;
import org.pkaq.eva.sys.user.convert.UserConvertImpl;
import org.pkaq.eva.sys.user.ctrl.AuthCtrl;
import org.pkaq.eva.sys.user.ctrl.UserCtrl;
import org.pkaq.eva.sys.user.service.UserService;
import org.pkaq.eva.sys.version.ClientVersionAdvice;
import org.pkaq.eva.sys.version.ClientVersionStore;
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

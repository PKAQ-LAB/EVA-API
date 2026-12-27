package org.pkaq.eva.sys;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.pkaq.eva.core.mvc.bo.IdCodeBo;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.sys.dict.bo.DictAoeBo;
import org.pkaq.eva.sys.dict.ctrl.DictCtrl;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.module.bo.ModuleAoeBo;
import org.pkaq.eva.sys.module.bo.ModuleFrozenBo;
import org.pkaq.eva.sys.module.bo.ModuleSortBo;
import org.pkaq.eva.sys.module.service.ModuleService;
import org.pkaq.eva.sys.platform.tenant.ctrl.TenantCtrl;
import org.pkaq.eva.sys.role.bo.RoleQueryBo;
import org.pkaq.eva.sys.role.ctrl.RoleCtrl;
import org.pkaq.eva.sys.tenant.pkg.service.TenantPackageService;
import org.pkaq.eva.sys.tenant.service.TenantService;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.ctrl.UserCtrl;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统管理接口契约注解测试。
 *
 * @author PKAQ
 */
class ManagementContractAnnotationTest {

    @Test
    void roleManagementExposesClosedCrudEndpoints() throws Exception {
        assertPostMapping(RoleCtrl.class.getMethod("checkUnique", IdCodeBo.class),
                "/checkUnique");
        assertPostMapping(RoleCtrl.class.getMethod("change", SingleArray.class),
                "/switch");
        assertNotNull(RoleCtrl.class.getMethod("get", long.class));
        assertBizLog(RoleCtrl.class.getMethod("list", RoleQueryBo.class),
                BizLogCodes.QUERY);
        assertBizLog(RoleCtrl.class.getMethod("del", SingleArray.class),
                BizLogCodes.DELETE);
    }

    @Test
    void userQueriesAndDeleteUseAccurateAuditTypes() throws Exception {
        assertBizLog(UserCtrl.class.getMethod("list", UserQueryBo.class),
                BizLogCodes.QUERY, "param:0");
        assertBizLog(UserCtrl.class.getMethod("get", Long.class), BizLogCodes.QUERY, "param:0");
        assertBizLog(UserCtrl.class.getMethod("del", SingleArray.class),
                BizLogCodes.DELETE);
        assertBizLog(UserCtrl.class.getMethod("change", SingleArray.class),
                BizLogCodes.UPDATE);
        assertBizLog(TenantCtrl.class.getMethod("change", SingleArray.class),
                BizLogCodes.UPDATE);
    }

    @Test
    void dictionaryWritesAreAuditedAndPostDeleteIsAvailable() throws Exception {
        Method delete = DictCtrl.class.getMethod("deleteDict", Long.class);
        assertPostMapping(delete, "/del/{id}");
        assertBizLog(delete, BizLogCodes.DELETE);
        assertBizLog(DictCtrl.class.getMethod("editDict", DictAoeBo.class), BizLogCodes.EDIT);
        assertBizLog(DictCtrl.class.getMethod("switchFrozen", SingleArray.class),
                BizLogCodes.UPDATE);
    }

    @Test
    void onlyPostCanDispatchDictionaryDeletion() throws Exception {
        var service = Mockito.mock(DictService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new DictCtrl(service)).build();
        String route = "/sys/dictionary/del/7";
        mvc.perform(get(route))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(head(route))
                .andExpect(status().isMethodNotAllowed());
        Mockito.verifyNoInteractions(service);
        mvc.perform(post(route))
                .andExpect(status().isOk());
        Mockito.verify(service).delDict(7L);
    }

    @Test
    void tenantPackageSwitchIsTransactional() throws Exception {
        Method method = TenantPackageService.class.getMethod(
                "switchFrozen", SingleArray.class);
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertArrayEquals(new Class<?>[]{Exception.class}, transactional.rollbackFor());
    }

    @Test
    void moduleAndTenantMultiTableWritesAreTransactional() throws Exception {
        assertTransactional(ModuleService.class.getMethod("deleteModule", java.util.Set.class));
        assertTransactional(ModuleService.class.getMethod("editModule", ModuleAoeBo.class));
        assertTransactional(ModuleService.class.getMethod("sortModule", ModuleSortBo.class));
        assertTransactional(ModuleService.class.getMethod(
                "switchFrozen", ModuleFrozenBo.class));
        assertTransactional(TenantService.class.getMethod("delete", java.util.Set.class));
        assertTransactional(TenantService.class.getMethod("switchFrozen", SingleArray.class));
    }

    private void assertPostMapping(Method method, String path) {
        PostMapping mapping = method.getAnnotation(PostMapping.class);
        assertNotNull(mapping);
        assertArrayEquals(new String[]{path}, mapping.value());
    }

    private void assertBizLog(Method method, BizLogCodes operateType) {
        BizLog bizLog = method.getAnnotation(BizLog.class);
        assertNotNull(bizLog);
        assertEquals(operateType, bizLog.operateType());
    }

    private void assertBizLog(Method method, BizLogCodes operateType, String arg) {
        assertBizLog(method, operateType);
        assertArrayEquals(new String[]{arg}, method.getAnnotation(BizLog.class).args());
    }

    private void assertTransactional(Method method) {
        Transactional transactional = method.getAnnotation(Transactional.class);
        assertNotNull(transactional);
        assertArrayEquals(new Class<?>[]{Exception.class}, transactional.rollbackFor());
    }
}

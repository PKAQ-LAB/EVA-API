package org.pkaq.eva.access.context;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 校验可信角色在单体、平台和租户范围内的管理权限。
 */
class RolePolicyTest {
    /**
     * 检查同一角色随身份与租户范围变化的授权结果。
     * 仅当角色、运行模式和租户匹配时允许管理，未验证用户一律拒绝。
     */
    @ParameterizedTest
    @CsvSource({
            "standalone,1,0,ROLE_ADMIN,true,false,false",
            "singleton,1,0,ROLE_ADMIN,true,false,false",
            "standalone,1,3,ROLE_ADMIN,false,false,false",
            "platform,1,0,ROLE_ADMIN,true,true,false",
            "platform,1,3,ROLE_ADMIN,false,false,false",
            "platform,1,3,ROLE_TENANT_ADMIN,true,false,true",
            "platform,1,0,ROLE_TENANT_ADMIN,false,false,false",
            "saas,1,3,ROLE_TENANT_ADMIN,true,false,true",
            "saas,1,0,ROLE_ADMIN,false,false,false",
            "saas,0,3,ROLE_TENANT_ADMIN,false,false,false",
            "platform,0,0,ROLE_ADMIN,false,false,false",
            "unknown,1,0,ROLE_ADMIN,false,false,false"
    })
    void checksRoleScope(String mode, long userId, long tenantId, String code,
                         boolean admin, boolean platform, boolean tenant) {
        CurrentUser user = new CurrentUser().setApplicationMode(mode).setUserId(userId).setTenantId(tenantId)
                .setRolesMap(Map.of(1L, new CurrentUser.GrantedRoles("管理员", code)));
        UserContext.runWith(user, () -> {
            assertEquals(admin, UserContext.isAdmin());
            assertEquals(platform, UserContext.isPlatformAdmin());
            assertEquals(tenant, UserContext.isTenantAdmin());
        });
    }
}

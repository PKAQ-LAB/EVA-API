package org.pkaq.eva.access.context;

import java.util.Objects;
import lombok.experimental.UtilityClass;
import org.pkaq.eva.access.constant.AccessConstants;

/**
 * 依据可信身份快照、部署模式及租户边界判断角色资格。
 */
@UtilityClass
class RolePolicy {
    /**
     * 判断当前执行人是否拥有指定角色。
     * 仅匹配可信角色映射中的完整编码，不使用角色名称或编号数组。
     */
    static boolean hasRole(CurrentUser user, String code) {
        return null != user && null != user.getRolesMap() && null != code && !code.isBlank()
                && user.getRolesMap().values().stream()
                .filter(Objects::nonNull).anyMatch(role -> code.equals(role.getCode()));
    }

    /**
     * 判断当前业务范围的管理员资格。
     * 单体只认可零租户的系统管理员，平台和租户分别按各自的身份边界判断。
     */
    static boolean isAdmin(CurrentUser user) {
        // 缺少可信身份时不得授予管理权限
        if (null == user) {
            return false;
        }

        String mode = user.getApplicationMode();
        boolean standalone = AccessConstants.MODE_STANDALONE.equalsIgnoreCase(mode)
                || AccessConstants.MODE_SINGLETON.equalsIgnoreCase(mode);
        return (standalone && user.getUserId() > 0L && 0L == user.getTenantId()
                && hasRole(user, AccessConstants.ADMIN_ROLE_NAME))
                || isPlatformAdmin(user) || isTenantAdmin(user);
    }

    /**
     * 判断平台管理员资格。
     * 仅平台模式下持有系统管理员角色的零租户账号可执行跨租户管理。
     */
    static boolean isPlatformAdmin(CurrentUser user) {
        return null != user && user.getUserId() > 0L && 0L == user.getTenantId()
                && AccessConstants.MODE_PLATFORM.equalsIgnoreCase(user.getApplicationMode())
                && hasRole(user, AccessConstants.ADMIN_ROLE_NAME);
    }

    /**
     * 判断当前租户的管理员资格。
     * 仅业务租户内由认证组件核实的内置管理员角色有效，不授予平台能力。
     */
    static boolean isTenantAdmin(CurrentUser user) {
        // 缺少可信身份时不得授予管理权限
        if (null == user) {
            return false;
        }

        String mode = user.getApplicationMode();
        boolean tenantMode = AccessConstants.MODE_PLATFORM.equalsIgnoreCase(mode)
                || AccessConstants.MODE_SAAS.equalsIgnoreCase(mode);
        return tenantMode && user.getUserId() > 0L && user.getTenantId() > 0L
                && hasRole(user, AccessConstants.TENANT_ADMIN_ROLE_NAME);
    }
}

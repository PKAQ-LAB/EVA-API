package org.pkaq.sys.version;

import org.pkaq.core.tenant.TenantContext;
import org.pkaq.core.threaduser.ThreadUserHelper;

/**
 * 在写入现场固定版本归属，避免事务结束后丢失租户上下文。共享范围与单体租户 0 分开计数。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
public record ClientVersionChanges(String field) {
    /** 当前租户的业务字典。 */
    public static ClientVersionChanges dictionary() {
        return dictionary(currentTenant());
    }

    /** 指定归属的业务字典。 */
    public static ClientVersionChanges dictionary(long tenantId) {
        return new ClientVersionChanges(tenantId + ":dict");
    }

    /** 核心库共享字典。 */
    public static ClientVersionChanges globalDictionary() {
        return new ClientVersionChanges("global:dict");
    }

    /** 当前租户菜单。 */
    public static ClientVersionChanges menu() {
        return new ClientVersionChanges(currentTenant() + ":menu");
    }

    /** 共享菜单定义。 */
    public static ClientVersionChanges globalMenu() {
        return new ClientVersionChanges("global:menu");
    }

    /** 当前租户角色或资源授权。 */
    public static ClientVersionChanges permissions() {
        return permissions(currentTenant());
    }

    /** 指定租户的授权变更。 */
    public static ClientVersionChanges permissions(long tenantId) {
        return new ClientVersionChanges(tenantId + ":perm");
    }

    /** 跨租户共享资源定义。 */
    public static ClientVersionChanges globalPermissions() {
        return new ClientVersionChanges("global:perm");
    }

    private static long currentTenant() {
        Long tenantId = TenantContext.tenantId();
        if (null != tenantId) {
            return tenantId;
        }
        var user = ThreadUserHelper.getCurrentUserOrNull();
        return null == user ? 0L : user.getTenantId();
    }
}

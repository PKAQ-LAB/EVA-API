package org.pkaq.sys.version;

import org.pkaq.core.tenant.TenantContext;
import org.pkaq.core.threaduser.ThreadUserHelper;

/**
 * 在写入现场固定版本归属，避免事务结束后丢失租户上下文。共享范围与单体租户 0 分开计数。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
public record ClientVersionChanges(
        // 客户端版本计数项
        String field) {
    /**
     * 当前租户的业务字典。
     * 以目标租户编号定位需递增的字典版本。
     */
    public static ClientVersionChanges dictionary() {
        return dictionary(currentTenant());
    }

    /**
     * 指定归属的业务字典。
     * 以目标租户编号定位需递增的字典版本。
     */
    public static ClientVersionChanges dictionary(long tenantId) {
        return new ClientVersionChanges(tenantId + ":dict");
    }

    /**
     * 核心库共享字典。
     * 递增所有租户共同使用的字典版本分量。
     */
    public static ClientVersionChanges globalDictionary() {
        return new ClientVersionChanges("global:dict");
    }

    /**
     * 当前租户菜单。
     * 从可信上下文取得租户并定位菜单版本。
     */
    public static ClientVersionChanges menu() {
        return new ClientVersionChanges(currentTenant() + ":menu");
    }

    /**
     * 共享菜单定义。
     * 使各租户下一次版本比较能识别共享菜单更新。
     */
    public static ClientVersionChanges globalMenu() {
        return new ClientVersionChanges("global:menu");
    }

    /**
     * 当前租户角色或资源授权。
     * 为指定租户生成权限版本更新事件。
     */
    public static ClientVersionChanges permissions() {
        return permissions(currentTenant());
    }

    /**
     * 指定租户的授权变更。
     * 为指定租户生成权限版本更新事件。
     */
    public static ClientVersionChanges permissions(long tenantId) {
        return new ClientVersionChanges(tenantId + ":perm");
    }

    /**
     * 跨租户共享资源定义。
     * 通知所有租户重新核对共享权限配置。
     */
    public static ClientVersionChanges globalPermissions() {
        return new ClientVersionChanges("global:perm");
    }

    /**
     * 确定业务变更所属租户。
     * 优先使用租户执行上下文，再从当前用户身份获取。
     */
    private static long currentTenant() {
        Long tenantId = TenantContext.tenantId();

        // 优先采用已绑定的租户范围记录变更
        if (null != tenantId) {
            return tenantId;
        }
        var user = ThreadUserHelper.getCurrentUserOrNull();
        return null == user ? 0L : user.getTenantId();
    }
}

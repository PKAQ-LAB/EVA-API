package org.pkaq.eva.access.event;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import org.pkaq.eva.access.tenant.TenantContext;
import org.springframework.context.ApplicationEvent;

/**
 * 模块资源授权变更事件。
 *
 * @author PKAQ
 */
@Getter
public class ModuleResourceChangedEvent extends ApplicationEvent {

    // 资源发生变化的角色 ID 集合
    private final Set<Long> roleIds;

    // 数据所属租户 ID
    private final Long tenantId;

    // 触发角色资源缓存失效的变更类型
    private final ChangeReason reason;

    /**
     * 创建模块资源变更通知。
     * 携带本次变更的作用范围，供权限变更监听器处理。
     */
    public ModuleResourceChangedEvent(Object source, Collection<Long> roleIds, ChangeReason reason) {
        this(source, currentTenantId(), roleIds, reason);
    }

    /**
     * 创建模块资源变更通知。
     * 携带本次变更的作用范围，供权限变更监听器处理。
     */
    public ModuleResourceChangedEvent(Object source, Long tenantId, Collection<Long> roleIds, ChangeReason reason) {
        super(source);
        this.tenantId = tenantId == null ? 0L : tenantId;
        this.roleIds = roleIds == null ? Set.of() : new HashSet<>(roleIds);
        this.reason = reason;
    }

    /**
     * 创建模块资源变更通知。
     * 携带本次变更的作用范围，供权限变更监听器处理。
     */
    public ModuleResourceChangedEvent(Object source, Long roleId, ChangeReason reason) {
        this(source, roleId == null ? Set.of() : Set.of(roleId), reason);
    }

    /**
     * 创建模块资源变更通知。
     * 携带本次变更的作用范围，供权限变更监听器处理。
     */
    public ModuleResourceChangedEvent(Object source, Long tenantId, Long roleId, ChangeReason reason) {
        this(source, tenantId, roleId == null ? Set.of() : Set.of(roleId), reason);
    }

    /**
     * 解析资源变更所属租户。
     * 从本次调用绑定的租户上下文中提取租户编号。
     */
    private static Long currentTenantId() {
        Long tenantId = TenantContext.tenantId();
        return tenantId == null ? 0L : tenantId;
    }

    /**
     * 资源授权变更原因。
     */
    public enum ChangeReason {
        MODULE_RESOURCE_CHANGED,
        MODULE_DELETED,
        ROLE_RESOURCE_CHANGED
    }
}

package org.pkaq.eva.auth.event;

import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.event.ModuleResourceChangedEvent;
import org.pkaq.eva.auth.adapter.rbac.service.RoleResourceCacheService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 模块资源变更监听器。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class ModuleResourceChangedListener {

    // 角色资源授权缓存服务
    private final RoleResourceCacheService roleResourceCacheService;

    /**
     * 业务事务提交后重建受影响角色的资源授权缓存。
     * 重建受影响角色的资源权限缓存。
     *
     * @param event 模块资源变更事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onModuleResourceChanged(ModuleResourceChangedEvent event) {
        roleResourceCacheService.rebuildRoleResources(event.getTenantId(), event.getRoleIds());
    }
}

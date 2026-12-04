package org.pkaq.core.auth.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.event.UserOfflineEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 用户下线事件监听器
 * <p>
 * 业务侧（用户冻结/删除、租户冻结/删除、改密等）发布 {@link UserOfflineEvent}，
 * 由此监听器统一调用 {@link IAuthSessionStore#removeUser} 清理 token。
 * <p>
 * 关键设计：
 * - {@code AFTER_COMMIT} 阶段触发：业务事务提交后才清 token，避免事务回滚后用户被无辜踢
 * - {@code fallbackExecution = true}：非事务上下文中也会触发（防御性）
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserOfflineListener {
    private final IAuthSessionStore sessions;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserOffline(UserOfflineEvent event) {
        boolean entireTenant = event.getReason() == UserOfflineEvent.OfflineReason.TENANT_FROZEN
                || event.getReason() == UserOfflineEvent.OfflineReason.TENANT_DELETED;
        if (entireTenant && event.getTenantId() != null && event.getTenantId() > 0L) {
            sessions.removeTenant(event.getTenantId());
            return;
        }
        if (event.getUids() == null || event.getUids().isEmpty()) {
            return;
        }
        log.info("[token-evict] reason={}, uids={}", event.getReason(), event.getUids());
        event.getUids().forEach(userId -> sessions.removeUser(event.getTenantId(), userId));
    }
}

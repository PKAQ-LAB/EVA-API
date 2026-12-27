package org.pkaq.eva.auth.jwt.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.account.event.UserOfflineEvent;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 用户下线事件监听器
 * <p>
 * 业务侧（用户冻结/删除、租户冻结/删除、改密等）发布 {@link UserOfflineEvent}，
 * 由此监听器统一调用 {@link CacheTokenUtil#removeTokens} 清理 token。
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
    // JWT 设备凭据缓存工具
    private final CacheTokenUtil cacheTokenUtil;

    /**
     * 执行账号下线通知。
     * 按事件指定范围失效登录并关联处理审计记录。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserOffline(UserOfflineEvent event) {
        boolean entireTenant = event.getReason() == UserOfflineEvent.OfflineReason.TENANT_FROZEN
                || event.getReason() == UserOfflineEvent.OfflineReason.TENANT_DELETED;

        // 整租户下线时撤销该业务租户的全部令牌
        if (entireTenant && event.getTenantId() != null && event.getTenantId() > 0L) {
            cacheTokenUtil.removeTenantTokens(event.getTenantId());
            return;
        }

        // 没有指定下线对象时不批量撤销凭据
        if (event.getUids() == null || event.getUids().isEmpty()) {
            return;
        }
        log.info("[token-evict] reason={}, uids={}", event.getReason(), event.getUids());
        cacheTokenUtil.removeTokens(event.getTenantId(), event.getUids());
    }
}

package org.pkaq.eva.account.event;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 用户下线领域事件
 * <p>
 * 业务侧（用户/租户冻结、删除、改密 等）发布此事件，
 * 由认证侧订阅做"清 token / 强制下线"等动作，避免业务模块直接依赖 web-auth。
 * <p>
 * 使用 {@link org.springframework.transaction.event.TransactionalEventListener}
 * + AFTER_COMMIT 订阅，可保证事务回滚时不会误踢用户。
 *
 * @author PKAQ
 */
@Getter
public class UserOfflineEvent extends ApplicationEvent {
    // 需要下线的用户 ID 集合
    private final Set<Long> uids;

    // token 缓存所属的可信租户 ID；0 表示 standalone/platform
    private final Long tenantId;

    // 触发原因（仅用于日志/审计；监听方的清 token 行为对所有 reason 一致）
    private final OfflineReason reason;

    /**
     * 构造用户下线通知。
     * 将需要失效的登录身份传递给会话清理逻辑。
     */
    public UserOfflineEvent(Object source, Collection<Long> uids, OfflineReason reason) {
        super(source);
        this.uids = (uids == null || uids.isEmpty()) ? Set.of() : new HashSet<>(uids);
        this.tenantId = 0L;
        this.reason = reason;
    }

    /**
     * 构造用户下线通知。
     * 将需要失效的登录身份传递给会话清理逻辑。
     */
    public UserOfflineEvent(Object source, Long uid, OfflineReason reason) {
        super(source);
        this.uids = uid == null ? Set.of() : Set.of(uid);
        this.tenantId = 0L;
        this.reason = reason;
    }

    /**
     * 构造用户下线通知。
     * 将需要失效的登录身份传递给会话清理逻辑。
     */
    public UserOfflineEvent(Object source, Long tenantId, Collection<Long> uids, OfflineReason reason) {
        super(source);
        this.tenantId = tenantId == null ? 0L : tenantId;
        this.uids = (uids == null || uids.isEmpty()) ? Set.of() : new HashSet<>(uids);
        this.reason = reason;
    }

    /**
     * 构造用户下线通知。
     * 将需要失效的登录身份传递给会话清理逻辑。
     */
    public UserOfflineEvent(Object source, Long tenantId, Long uid, OfflineReason reason) {
        this(source, tenantId, uid == null ? Set.of() : Set.of(uid), reason);
    }

    /**
     * 下线触发场景，订阅方可按 reason 决定是否过滤
     */
    public enum OfflineReason {
        /** 用户被管理员冻结 */
        USER_FROZEN,
        /** 用户被删除 */
        USER_DELETED,
        /** 用户改密（含本人和管理员重置） */
        PASSWORD_CHANGED,
        /** 所属租户被冻结 */
        TENANT_FROZEN,
        /** 所属租户被删除 */
        TENANT_DELETED
    }
}

package org.pkaq.eva.log.tenant;

import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.tenant.TenantContext;
import org.slf4j.MDC;

/**
 * 日志租户上下文，不改变认证身份或数据库路由。
 *
 * @author PKAQ
 * @date 2026-11-11
 */
public final class TenantLogContext {
    /** 日志专用的可信租户标识。 */
    public static final String KEY = "evaLogTenantId";

    /**
     * 初始化租户日志上下文。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private TenantLogContext() {
    }

    /**
     * 获取事件所属租户，优先保留日志显式身份，避免核心库路由改变归属。
     * 优先使用显式日志上下文，缺失时再检查业务上下文。
     */
    public static String getTenantId() {
        String explicit = MDC.get(KEY);

        // 显式日志身份优先于临时数据库路由。
        if (explicit != null) {
            return explicit;
        }
        CurrentUser user = UserContext.currentOrNull();
        Long tenantId = user == null ? TenantContext.tenantId() : Long.valueOf(user.getTenantId());
        return tenantId == null ? null : tenantId.toString();
    }

    /**
     * 在可信租户归属下输出日志，退出时恢复调用者原上下文。
     * 在指定租户的日志上下文中运行回调，结束后恢复原值。
     */
    public static void runWithTenant(Long tenantId, Runnable action) {
        String previous = MDC.get(KEY);
        try {
            // 未知身份不能继承线程池残留的租户。
            MDC.put(KEY, tenantId == null ? "0" : tenantId.toString());
            action.run();
        } finally {
            // 包含异常和调用者执行策略，均恢复原值。
            if (previous == null) {
                MDC.remove(KEY);
            } else {
                MDC.put(KEY, previous);
            }
        }
    }
}

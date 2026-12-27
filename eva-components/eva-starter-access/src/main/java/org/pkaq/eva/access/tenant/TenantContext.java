package org.pkaq.eva.access.tenant;

/**
 * 服务端可信租户 schema 上下文；不得从请求参数直接写入。
 *
 * @author PKAQ
 */
public final class TenantContext {
    private static final ThreadLocal<State> CONTEXT = new ThreadLocal<>();

    /**
     * 初始化租户上下文。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private TenantContext() {
    }

    /**
     * 绑定租户上下文。
     * 将租户编号与对应的数据库模式作为同一份线程状态保存。
     */
    public static void bind(Long tenantId, String schemaName) {
        CONTEXT.set(new State(tenantId, schemaName));
    }

    /**
     * 租户编号。
     * 从绑定的租户上下文取编号，未绑定时返回空值。
     */
    public static Long tenantId() {
        State state = CONTEXT.get();
        return state == null ? null : state.tenantId();
    }

    /**
     * Schema 名。
     * 从当前租户状态读取数据库模式名，未绑定时返回空值。
     */
    public static String schemaName() {
        State state = CONTEXT.get();
        return state == null ? null : state.schemaName();
    }

    /**
     * 清空租户上下文。
     * 移除当前线程绑定，防止复用线程携带上次请求的租户。
     */
    public static void clear() {
        CONTEXT.remove();
    }

    /**
     * 记录当前线程正在使用的租户及数据库模式，供嵌套路由结束后恢复。
     */
    private record State(
            // 数据所属租户 ID
            Long tenantId,
            // 当前数据所属的数据库模式名
            String schemaName) {
    }
}

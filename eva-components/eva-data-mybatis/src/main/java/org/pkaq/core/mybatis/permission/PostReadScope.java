package org.pkaq.core.mybatis.permission;

import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 指定岗位仅在当前主体的同步纯读取调用中贡献范围。
 * @author PKAQ
 * @date 2026-11-01
 */
public final class PostReadScope {
    private static final ThreadLocal<Subject> READ = new ThreadLocal<>();
    private static final ThreadLocal<String> SELECT = new ThreadLocal<>();

    /**
     * 初始化岗位读取范围。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private PostReadScope() {
    }

    /**
     * 由明确登记的控制器方法打开，异步线程不继承。
     * 在本次读取期间绑定请求主体，结束时恢复外层授权状态。
     */
    public static Window read() {
        Subject previous = READ.get();
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        READ.set(user == null ? null : new Subject(user, user.getUserId(), user.getTenantId()));
        return () -> restore(READ, previous);
    }

    /**
     * 仅由实际SELECT语句的拦截入口打开。
     * 记录本次实际执行的查询语句，关闭窗口时还原上一条语句。
     */
    public static Window select(String statement) {
        String previous = SELECT.get();
        SELECT.set(statement);
        return () -> restore(SELECT, previous);
    }

    /**
     * 三条件及主体身份必须同时匹配，方法名或HTTP动作不作为依据。
     * 比较已绑定主体、当前身份和实际查询语句，防止授权被其他查询借用。
     */
    public static boolean allows(String statement) {
        Subject subject = READ.get();
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        return subject != null && user == subject.user() && user.getUserId() == subject.id()
                && user.getTenantId() == subject.tenant() && statement != null && statement.equals(SELECT.get())
                && TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }

    /**
     * 恢复外层岗位读取范围。
     * 外层没有绑定时移除当前值，否则重新绑定先前的授权范围。
     */
    private static <T> void restore(ThreadLocal<T> slot, T previous) {
        // 退出最外层读取时移除线程绑定
        if (previous == null) {
            slot.remove();
        } else {
            slot.set(previous);
        }
    }

    /**
     * 窗口退出不引入受检异常。
     */
    public interface Window extends AutoCloseable {
        /**
         * 关闭窗口。
         * 离开查询窗口时恢复上一层授权状态。
         */
        @Override
        void close();
    }

    /**
     * 固定岗位准入判断所依据的用户身份和租户，防止跨上下文复用。
     */
    private record Subject(
            // 当前登录身份
            ThreadUser user,
            // 接受岗位权限校验的用户 ID
            long id,
            // 接受岗位权限校验的租户 ID
            long tenant) {
    }
}

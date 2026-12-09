package org.pkaq.core.mybatis.log;

import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;

import java.util.Set;
import java.util.function.Supplier;

/**
 * 登录日志专用同步窗口，历史授权与系统写入互不替代。
 * @author PKAQ
 * @date 2026-10-30
 */
public final class LoginLogQueryScope {
    private static final String MAPPER = "org.pkaq.core.auth.adapter.mybatis.audit.mapper.LoginLogMapper.";
    private static final Set<String> HISTORY = Set.of("selectHistoryDetail", "selectHistoryPage",
            "selectHistoryPage_mpCount");
    private static final Set<String> SYSTEM = Set.of(
            "selectRiskDeviceCount", "selectRiskLastLogin", "getSessionUserName", "update");
    private static final ThreadLocal<ReadScope> READ = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> STORAGE = new ThreadLocal<>();

    /**
     * 初始化登录日志查询范围。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private LoginLogQueryScope() {
    }

    /**
     * 在已完成资格核验后固定主体及租户条件，退出时恢复外层窗口。
     * 在回调期间绑定获准查询历史登录日志的身份与租户范围。
     */
    public static <T> T read(Long tenantId, Supplier<T> action) {
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();

        // 建立历史读取窗口前核实当前身份和租户边界
        if (user == null || user.getUserId() <= 0L || user.getTenantId() < 0L
                || tenantId != null && tenantId < 0L
                || user.getTenantId() > 0L && !Long.valueOf(user.getTenantId()).equals(tenantId)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        ReadScope previous = READ.get();
        READ.set(new ReadScope(user, user.getUserId(), user.getTenantId(), tenantId));
        try {
            return action.get();
        } finally {
            // 退出最外层历史查询时移除读取窗口
            if (previous == null) {
                READ.remove();
            } else {
                READ.set(previous);
            }
        }
    }

    /**
     * 系统写事务窗口不提供人类历史读取资格。
     * 仅在执行存储回调期间开放内部写入，完成后恢复原状态。
     */
    public static void write(Runnable action) {
        Boolean previous = STORAGE.get();
        STORAGE.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            // 内部存储调用结束后清理本层授权
            if (previous == null) {
                STORAGE.remove();
            } else {
                STORAGE.set(previous);
            }
        }
    }

    /**
     * 对固定历史语句核验当前身份，并返回不可由查询参数放宽的租户条件。
     * 同时核对历史查询语句、授权窗口和请求身份。
     */
    public static Long requireHistory(String statement) {
        ReadScope scope = READ.get();
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();

        // 拒绝在其他身份或未授权查询窗口中读取登录历史
        if (!isHistory(statement) || scope == null || user != scope.user()
                || user.getUserId() != scope.userId() || user.getTenantId() != scope.subjectTenant()) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        return scope.tenantId();
    }

    /**
     * 仅允许统一存储窗口内的固定风险查询及会话更新。
     * 只有允许的内部语句可以在存储窗口中执行。
     */
    public static void requireStorage(String statement) {
        // 禁止普通业务语句借用登录日志内部存储权限
        if (!isSystem(statement) || !Boolean.TRUE.equals(STORAGE.get())) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 判断历史专用语句，禁止按整个 Mapper 前缀豁免。
     * 对照登录日志映射器前缀与历史查询白名单识别语句。
     */
    public static boolean isHistory(String statement) {
        return statement != null && statement.startsWith(MAPPER)
                && HISTORY.contains(statement.substring(MAPPER.length()));
    }

    /**
     * 判断系统固定语句，禁止将风控窗口用于历史查询。
     * 对照登录日志映射器前缀与内部存储语句集合检查调用。
     */
    public static boolean isSystem(String statement) {
        return statement != null && statement.startsWith(MAPPER)
                && SYSTEM.contains(statement.substring(MAPPER.length()));
    }

    /**
     * 限定登录日志查询使用的访问者身份、所属租户和目标租户范围。
     */
    private record ReadScope(
            // 当前登录身份
            ThreadUser user,
            // 用户账号 ID
            long userId,
            // 执行查询的用户所属租户 ID
            long subjectTenant,
            // 授权查询的目标租户 ID，平台全局查询时为空
            Long tenantId) {
    }
}

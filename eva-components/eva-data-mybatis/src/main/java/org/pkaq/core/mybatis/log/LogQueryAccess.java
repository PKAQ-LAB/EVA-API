package org.pkaq.core.mybatis.log;

import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.context.CurrentUser;
import org.pkaq.core.context.UserContext;

import java.util.Set;

/**
 * 日志读取的身份与数据范围守卫。
 *
 * @author PKAQ
 * @date 2026-10-23
 */
public final class LogQueryAccess {
    /**
     * 初始化日志查询访问。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private LogQueryAccess() {
    }

    /**
     * 保留原调用方式，默认检查全部数据范围。
     * 检查查询者是否具备访问全部目标记录的资格。
     */
    public static void requireAll() {
        requireAll(true);
    }

    /**
     * 关闭数据权限时只检查身份，租户范围仍由查询条件限制。
     * 检查查询者是否具备访问全部目标记录的资格。
     */
    public static void requireAll(boolean dataPermissionEnabled) {
        CurrentUser user = UserContext.currentOrNull();

        // 无论权限开关如何，都必须有已认证的用户和租户
        if (user == null || user.getUserId() <= 0L || user.getTenantId() < 0L) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 开启数据权限后，才要求具备全部数据范围
        if (dataPermissionEnabled && (user.getDataScopes() == null || user.getDataScopes().stream()
                .noneMatch(scope -> scope != null && "0000".equals(scope.getCode())))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 校验审计表专用的读取与写入范围。
     * 只有已通过独立范围校验的语句才跳过普通数据范围，其他语句继续交由通用拦截器。
     */
    public static boolean checkDedicatedScope(String tableName, String mappedStatementId) {
        // 登录日志使用专门的历史读取和内部存储权限
        if ("sys_login_log".equals(tableName)) {
            // 历史查询必须处于已授权的登录日志读取窗口
            if (LoginLogQueryScope.isHistory(mappedStatementId)) {
                LoginLogQueryScope.requireHistory(mappedStatementId);
                return true;
            }

            // 内部写入和风险查询使用受控的存储窗口
            if (LoginLogQueryScope.isSystem(mappedStatementId)) {
                LoginLogQueryScope.requireStorage(mappedStatementId);
                return true;
            }
        }

        // 开放接口调用记录必须通过集中审计授权
        if ("api_call_log".equals(tableName)) {
            OpenApiAuditQueryScope.requireAuthorized(mappedStatementId);
            return true;
        }
        // 仅保护日志读取语句，后台写入和归档不能依赖请求身份。
        if (Set.of("log_biz", "log_biz_archive", "log_error").contains(tableName)
                && (mappedStatementId.startsWith("org.pkaq.core.mybatis.log.mapper.BusinessLogMapper.select")
                || mappedStatementId.startsWith("org.pkaq.core.mybatis.log.mapper.BusinessLogMapper.countLogs")
                || mappedStatementId.startsWith("org.pkaq.core.mybatis.exception.mapper.ErrorIncidentMapper.select"))) {
            requireAll();
        }
        return false;
    }
}

package org.pkaq.core.auth.adapter.mybatis.audit.mapper;

import org.pkaq.core.mybatis.log.LoginLogQueryScope;

/**
 * 每次构建 SQL 都核验登录日志窗口，关闭数据插件也不能绕过。
 * @author PKAQ
 * @date 2026-10-30
 */
public final class LoginLogSqlProvider {
    private static final String MAPPER = LoginLogMapper.class.getName() + ".";

    /**
     * 限制登录日志 SQL 工具实例化。
     * 查询语句由映射器按场景调用，无需保存请求状态。
     */
    private LoginLogSqlProvider() {
    }

    /**
     * 详情始终包含授权窗口固定的租户条件。
     * 以日志主键为条件，读取保存时的身份和客户端信息。
     */
    public static String detail() {
        return "SELECT * FROM SYS_LOGIN_LOG WHERE ID = #{id}" + tenantCondition("selectHistoryDetail");
    }

    /**
     * 分页筛选只缩小固定的授权范围，分页插件从相同 SQL 生成 count。
     * 按非空条件追加过滤，保持姓名与账号同时生效。
     */
    public static String page() {
        return "<script>SELECT * FROM SYS_LOGIN_LOG WHERE 1 = 1" + tenantCondition("selectHistoryPage") + """
                <if test="query.account != null and query.account.trim() != ''">
                    AND ACCOUNT LIKE CONCAT('%', #{query.account}, '%')
                </if>
                <if test="query.userName != null and query.userName.trim() != ''">
                    AND STRPOS(LOWER(USER_NAME), LOWER(TRIM(#{query.userName}))) > 0
                </if>
                <if test="query.success != null">AND SUCCESS = #{query.success}</if>
                <if test="query.sessionId != null and query.sessionId.trim() != ''">
                    AND SESSION_ID = #{query.sessionId}
                </if>
                <if test="query.ip != null and query.ip.trim() != ''">AND IP = #{query.ip}</if>
                <if test="query.riskFlag != null and query.riskFlag.trim() != ''">
                    AND RISK_FLAGS LIKE CONCAT('%', #{query.riskFlag}, '%')
                </if>
                <if test="query.begin != null">AND UTC_CREATE &gt;= #{query.begin}</if>
                <if test="query.end != null">AND UTC_CREATE &lt;= #{query.end}</if>
                ORDER BY UTC_CREATE DESC</script>
                """;
    }

    /**
     * 风险设备计数只在系统存储窗口内按原有可信条件执行。
     * 限定账号、设备和租户，避免其他用户的记录干扰风险判断。
     */
    public static String riskCount() {
        LoginLogQueryScope.requireStorage(MAPPER + "selectRiskDeviceCount");
        return """
                SELECT COUNT(*) FROM SYS_LOGIN_LOG WHERE TENANT_ID = #{tenantId}
                AND USER_ID = #{userId} AND SUCCESS = TRUE AND DEVICE_FINGERPRINT = #{fingerprint}
                """;
    }

    /**
     * 最近登录查询不借用人类管理员资格。
     * 按时间倒序选取符合条件的上一条成功记录。
     */
    public static String riskLast() {
        LoginLogQueryScope.requireStorage(MAPPER + "selectRiskLastLogin");
        return """
                SELECT * FROM SYS_LOGIN_LOG WHERE TENANT_ID = #{tenantId}
                AND USER_ID = #{userId} AND SUCCESS = TRUE AND LOGIN_TYPE = 'PASSWORD'
                ORDER BY UTC_CREATE DESC LIMIT 1
                """;
    }

    /**
     * 退出事件只复用本次登录的快照，不依赖退出时的档案或请求参数。
     * 通过账号标识关联档案，避免以名称反查用户。
     */
    public static String sessionUserName() {
        LoginLogQueryScope.requireStorage(MAPPER + "getSessionUserName");
        return """
                SELECT USER_NAME FROM SYS_LOGIN_LOG
                WHERE TENANT_ID = #{tenantId} AND USER_ID = #{userId} AND SESSION_ID = #{sessionId}
                    AND LOGIN_TYPE = 'PASSWORD' AND SUCCESS = TRUE
                ORDER BY UTC_CREATE DESC, ID DESC LIMIT 1
                """;
    }

    /**
     * 限定登录事件的租户范围。
     * 按查询上下文决定是否追加租户条件。
     */
    private static String tenantCondition(String method) {
        Long tenantId = LoginLogQueryScope.requireHistory(MAPPER + method);
        // 数值只来自已核验的同步授权窗口，查询对象不能删除或替换此条件。
        return tenantId == null ? "" : " AND TENANT_ID = " + tenantId;
    }
}

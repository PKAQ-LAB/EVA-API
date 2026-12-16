package org.pkaq.config;

import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import org.pkaq.core.annotation.Ignore;
import org.pkaq.core.mybatis.enums.DataPermissionEnumm;
import org.pkaq.core.mybatis.log.LogQueryAccess;
import org.pkaq.core.mybatis.log.LoginLogQueryScope;
import org.pkaq.core.mybatis.permission.PostReadScope;
import org.pkaq.core.mybatis.log.OpenApiAuditQueryScope;
import org.pkaq.core.properties.DataPermission;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

/**
 * MyBatis-Plus 数据权限处理器。
 *
 * @author PKAQ
 */
@Slf4j
@RequiredArgsConstructor
public class MybatisPlusDataPermissionHandler implements MultiDataPermissionHandler {
    private static final String DENY_ALL_SQL = "1 = 0";
    private static final Set<String> INTERNAL_TABLES = Set.of(
            // 资料通过 JOIN 账号获取数据范围，本身没有创建人或修改人字段。
            "sys_account_profile",
            "sys_roleuser_ref", "sys_roleres_ref", "sys_postuser_ref",
            "sys_tenant_resource", "sys_tenant_package_resource", "sys_tenant_role");

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 无需数据权限处理的映射语句缓存
    private final ConcurrentMap<String, Boolean> ignoredStatementCache = new ConcurrentHashMap<>();

    /**
     * 为当前表生成数据权限条件。
     * 根据当前身份和查询表构建数据范围表达式。
     *
     * @param table 数据表
     * @param where 原查询条件
     * @param mappedStatementId Mapper 方法标识
     * @return 需要追加的数据权限条件；无需限制时返回 null
     */
    @Override
    public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
        // 登录日志使用专门的历史读取和内部存储权限
        if ("sys_login_log".equals(normalizeTableName(table.getName()))) {
            // 历史查询必须处于已授权的登录日志读取窗口
            if (LoginLogQueryScope.isHistory(mappedStatementId)) {
                LoginLogQueryScope.requireHistory(mappedStatementId);
                return null;
            }

            // 内部写入和风险查询使用受控的存储窗口
            if (LoginLogQueryScope.isSystem(mappedStatementId)) {
                LoginLogQueryScope.requireStorage(mappedStatementId);
                return null;
            }
        }

        // 开放接口调用记录必须通过集中审计授权
        if ("api_call_log".equals(normalizeTableName(table.getName()))) {
            OpenApiAuditQueryScope.requireAuthorized(mappedStatementId);
            return null;
        }
        // 仅保护日志读取语句，后台写入和归档不能依赖请求身份。
        if (Set.of("log_biz", "log_biz_archive", "log_error").contains(normalizeTableName(table.getName()))
                && (mappedStatementId.startsWith("org.pkaq.core.mybatis.log.mapper.BusinessLogMapper.select")
                || mappedStatementId.startsWith("org.pkaq.core.mybatis.log.mapper.BusinessLogMapper.countLogs")
                || mappedStatementId.startsWith("org.pkaq.core.mybatis.exception.mapper.ErrorIncidentMapper.select"))) {
            LogQueryAccess.requireAll();
        }
        DataPermission config = this.evaConfig.getDataPermission();

        // 未启用数据过滤或命中明确豁免时不追加普通范围条件
        if (!config.isEnable() || shouldIgnore(table, mappedStatementId, config)) {
            return null;
        }
        ThreadUser currentUser = ThreadUserHelper.getCurrentUserOrNull();

        // 缺少当前身份时不在此处构造用户范围表达式
        if (currentUser == null) {
            return null;
        }

        try {
            return CCJSqlParserUtil.parseCondExpression(buildPermissionSql(table, currentUser, mappedStatementId));
        } catch (Exception exception) {
            log.error("数据权限 SQL 生成失败，statementId={}, table={}", mappedStatementId, table, exception);
            try {
                return CCJSqlParserUtil.parseCondExpression(DENY_ALL_SQL, false);
            } catch (Exception denyException) {
                throw new IllegalStateException("无法生成拒绝访问的数据权限条件", denyException);
            }
        }
    }

    /**
     * 构造权限SQL。
     * 按角色授予的数据范围拼接可访问记录的条件。
     */
    private String buildPermissionSql(Table table, ThreadUser currentUser, String statementId) {
        List<ThreadUser.DataScope> scopes = currentUser.getDataScopes();

        // 没有可用数据范围时拒绝访问全部记录
        if (scopes == null || scopes.isEmpty()) {
            return DENY_ALL_SQL;
        }

        // 角色范围包含全部数据时无需继续拼接限制
        if (scopes.stream().anyMatch(scope -> scope != null
                && DataPermissionEnumm.ALL.getCode().equals(scope.getCode()))) {
            return "1 = 1";
        }

        String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
        String createId = qualifier + ".CREATE_ID";
        String modifyId = qualifier + ".MODIFY_ID";
        long userId = currentUser.getUserId();
        long deptId = currentUser.getDeptId();
        Set<String> conditions = new HashSet<>();

        // 合并各角色允许访问的数据范围
        for (ThreadUser.DataScope scope : scopes) {
            // 忽略未提供的范围项
            if (scope == null) {
                continue;
            }
            DataPermissionEnumm permission = DataPermissionEnumm.getByCode(scope.getCode());

            // 不把未知范围编码解释为授权
            if (permission == null) {
                continue;
            }

            // 按数据范围类型构造对应的查询条件
            switch (permission) {
                case POST_LIMIT -> {
                    // 仅在岗位匹配且处于获准的读取窗口时开放范围
                    if (scope.isPostEligible() && scope.getPostIds() != null && !scope.getPostIds().isEmpty()
                            && PostReadScope.allows(statementId)) {
                        conditions.add("1 = 1");
                    }
                }
                case CREATOR_LIMIT -> conditions.add(ownerCondition(createId, modifyId, userId));
                case DEPT_ONLY_LIMIT -> addDepartmentCondition(conditions, createId, modifyId, deptId);
                case DEPT_AND_CHILDREN_LIMIT -> addDepartmentTreeCondition(
                        conditions, createId, modifyId, deptId);
                case DEPT_LIMIT -> addSpecifiedDepartmentCondition(
                        conditions, createId, modifyId, scope.getOrgIds());
                default -> {
                    // 未实现的权限类型不得隐式放行。
                }
            }
        }
        return conditions.isEmpty() ? DENY_ALL_SQL : "(" + String.join(" OR ", conditions) + ")";
    }

    /**
     * 添加部门条件。
     * 以当前用户的部门标识限制可访问的记录。
     */
    private void addDepartmentCondition(Set<String> conditions, String createId, String modifyId, long deptId) {
        // 只使用有效部门编号生成归属条件
        if (deptId > 0L) {
            conditions.add(departmentCondition(createId, modifyId, "dp_user.DEPT_ID = " + deptId));
        }
    }

    /**
     * 添加部门树条件。
     * 将当前部门及其下级组织纳入可读范围。
     */
    private void addDepartmentTreeCondition(Set<String> conditions, String createId, String modifyId, long deptId) {
        // 无法确定部门时不展开下级组织
        if (deptId <= 0L) {
            return;
        }
        String predicate = "dp_user.DEPT_ID IN (SELECT dp_org.ID FROM SYS_ORGANIZATION dp_org "
                + "WHERE dp_org.DELETED = 0 AND (dp_org.ID = " + deptId
                + " OR dp_org.PATH LIKE '%/" + deptId + "/%'))";
        conditions.add(departmentCondition(createId, modifyId, predicate));
    }

    /**
     * 添加指定部门条件。
     * 按已授权的部门编号集合追加范围条件。
     */
    private void addSpecifiedDepartmentCondition(Set<String> conditions,
                                                  String createId,
                                                  String modifyId,
                                                  Collection<Long> ids) {
        String orgIds = validIds(ids);

        // 只在有合法授权部门时生成匹配条件
        if (!orgIds.isEmpty()) {
            conditions.add(departmentCondition(createId, modifyId, "dp_user.DEPT_ID IN (" + orgIds + ")"));
        }
    }

    /**
     * 归属条件。
     * 以记录创建人或修改人与当前身份的关系判断归属。
     */
    private String ownerCondition(String createId, String modifyId, long userId) {
        return "(" + createId + " = " + userId + " OR " + modifyId + " = " + userId + ")";
    }

    /**
     * 部门条件。
     * 依据创建人和修改人的档案归属生成部门匹配条件。
     */
    private String departmentCondition(String createId, String modifyId, String departmentPredicate) {
        return "EXISTS (SELECT 1 FROM SYS_ACCOUNT_PROFILE dp_user JOIN SYS_ACCOUNT dp_account "
                + "ON dp_account.ID = dp_user.ACCOUNT_ID WHERE dp_account.DELETED = 0 AND dp_user.ACCOUNT_ID IN ("
                + createId + ", " + modifyId + ") AND " + departmentPredicate + ")";
    }

    /**
     * 有效编号集合。
     * 过滤不可用的标识，避免无效编号进入查询条件。
     */
    private String validIds(Collection<Long> ids) {
        // 没有指定部门时不拼接编号
        if (ids == null) {
            return "";
        }
        return ids.stream().filter(id -> id != null && id > 0L).distinct()
                .map(String::valueOf).collect(Collectors.joining(", "));
    }

    /**
     * 判断是否需要忽略。
     * 在构造过滤表达式前核对查询的豁免条件。
     */
    private boolean shouldIgnore(Table table, String statementId, DataPermission config) {
        String tableName = normalizeTableName(table.getName());

        // 内部表及明确排除的表不使用通用过滤表达式
        if (INTERNAL_TABLES.contains(tableName) || containsIgnoreCase(config.getExcludeTables(), tableName)) {
            return true;
        }

        // 按映射语句的完整标识核对显式排除项
        if (containsIgnoreCase(config.getExcludeStatements(), statementId)) {
            return true;
        }
        return this.ignoredStatementCache.computeIfAbsent(statementId, this::hasIgnoreAnnotation);
    }

    /**
     * 检查是否包含忽略注解。
     * 查看映射方法或其声明类型上的权限豁免标记。
     */
    private boolean hasIgnoreAnnotation(String statementId) {
        int separator = statementId.lastIndexOf('.');

        // 无法分离映射接口和方法名时不推断豁免
        if (separator <= 0 || separator == statementId.length() - 1) {
            return false;
        }
        String className = statementId.substring(0, separator);
        String methodName = statementId.substring(separator + 1);
        try {
            Class<?> mapperClass = Class.forName(className);

            // 优先检查映射接口整体声明的豁免
            if (mapperClass.isAnnotationPresent(Ignore.class)) {
                return true;
            }

            // 查找目标映射方法上的权限标记
            for (Method method : mapperClass.getMethods()) {
                // 仅对名称匹配且明确声明豁免的方法放行
                if (methodName.equals(method.getName()) && method.isAnnotationPresent(Ignore.class)) {
                    return true;
                }
            }
        } catch (ClassNotFoundException exception) {
            log.debug("无法加载 Mapper 类型，按未忽略数据权限处理: {}", className);
        }
        return false;
    }

    /**
     * 包含忽略大小写。
     * 忽略大小写核对目标值是否已在配置集合中。
     */
    private boolean containsIgnoreCase(List<String> values, String expected) {
        // 缺少候选集合或匹配目标时不视为命中
        if (values == null || expected == null) {
            return false;
        }
        return values.stream().filter(value -> value != null).map(String::trim)
                .anyMatch(value -> value.equalsIgnoreCase(expected));
    }

    /**
     * 规范化数据表名称。
     * 统一表名写法，供内部表与过滤规则匹配。
     */
    private String normalizeTableName(String tableName) {
        int separator = tableName.lastIndexOf('.');
        String simpleName = separator >= 0 ? tableName.substring(separator + 1) : tableName;
        return simpleName.replace("`", "").replace("\"", "").toLowerCase(Locale.ROOT);
    }
}

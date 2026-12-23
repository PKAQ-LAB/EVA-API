package org.pkaq.core.context;

import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.context.CurrentUser.GrantedRoles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 管理当前业务调用的用户身份，供认证、租户路由、数据权限和审计使用。
 * 身份由调用方校验后绑定，匿名调用不创建默认用户，也不访问会话存储。
 */
public final class UserContext {
    // 未绑定时不能使用平台租户标识 0。
    private static final long NO_ID = -1L;

    // 身份只在绑定的执行范围内有效，内层调用结束后恢复外层身份。
    private static final ScopedValue<CurrentUser> CURRENT_USER = ScopedValue.newInstance();

    /**
     * 限制上下文的创建方式。
     * 调用方通过静态方法绑定和读取身份。
     */
    private UserContext() {
    }

    /**
     * 获取已绑定的用户。
     * 必须具有身份的业务使用此入口，未绑定时由作用域抛出 NoSuchElementException。
     */
    public static CurrentUser current() {
        return CURRENT_USER.get();
    }

    /**
     * 查询可选身份。
     * 匿名请求和未指定执行人的后台任务返回空值。
     */
    public static CurrentUser currentOrNull() {
        return CURRENT_USER.isBound() ? CURRENT_USER.get() : null;
    }

    /**
     * 以指定的可信身份执行业务。
     * 登录请求和后台任务都要显式提供身份，正常返回或异常退出时自动恢复先前绑定。
     */
    public static void runWith(CurrentUser user, Runnable action) {
        ScopedValue.where(CURRENT_USER, Objects.requireNonNull(user, "执行用户不能为空")).run(action);
    }

    /**
     * 读取用户属性。
     * 仅在没有绑定身份时使用回退值，已绑定用户的字段保留原值。
     */
    private static <T> T read(Function<CurrentUser, T> getter, T fallback) {
        CurrentUser user = currentOrNull();
        return user == null ? fallback : getter.apply(user);
    }

    /**
     * 获取用户标识。
     * 未绑定身份时返回 -1。
     */
    public static long getUserId() {
        return read(CurrentUser::getUserId, NO_ID);
    }

    /**
     * 获取用户姓名。
     * 未绑定身份时返回空值。
     */
    public static String getUserName() {
        return read(CurrentUser::getName, null);
    }

    /**
     * 获取登录账号。
     * 未绑定身份时返回空值。
     */
    public static String getAccount() {
        return read(CurrentUser::getAccount, null);
    }

    /**
     * 获取用户手机号。
     * 未绑定身份时返回空值。
     */
    public static String getTel() {
        return read(CurrentUser::getTel, null);
    }

    /**
     * 获取租户标识。
     * 未绑定身份时返回 -1。
     */
    public static long getTenantId() {
        return read(CurrentUser::getTenantId, NO_ID);
    }

    /**
     * 获取租户编码。
     * 未绑定身份时返回空字符串。
     */
    public static String getTenantCode() {
        return read(CurrentUser::getTenantCode, "");
    }

    /**
     * 获取部门标识。
     * 未绑定身份时返回 -1。
     */
    public static long getOrgId() {
        return read(CurrentUser::getDeptId, NO_ID);
    }

    /**
     * 获取岗位标识。
     * 未绑定身份时返回 -1。
     */
    public static long getPostId() {
        return read(CurrentUser::getPostId, NO_ID);
    }

    /**
     * 获取当前模块标识。
     * 未绑定身份时返回 -1。
     */
    public static long getMid() {
        return read(CurrentUser::getModuleId, NO_ID);
    }

    /**
     * 获取当前模块编码。
     * 未绑定身份时返回空字符串。
     */
    public static String getMcode() {
        return read(CurrentUser::getModuleCode, "");
    }

    /**
     * 获取设备类型。
     * 未绑定身份时返回空字符串。
     */
    public static String getDevice() {
        return read(CurrentUser::getDevice, "");
    }

    /**
     * 获取客户端版本。
     * 未绑定身份时返回空字符串。
     */
    public static String getVersion() {
        return read(CurrentUser::getVersion, "");
    }

    /**
     * 获取授予当前用户的角色。
     * 匿名或未分配角色时返回空映射。
     */
    public static Map<Long, GrantedRoles> getGrantedRoles() {
        Map<Long, GrantedRoles> roles = read(CurrentUser::getRolesMap, null);
        return roles == null ? Map.of() : roles;
    }

    /**
     * 获取角色明细。
     * 按授权映射的迭代顺序返回独立列表。
     */
    public static List<GrantedRoles> getGrantedRoleList() {
        return new ArrayList<>(getGrantedRoles().values());
    }

    /**
     * 获取角色标识。
     * 从授权映射的键生成只读列表。
     */
    public static List<Long> getRoleIdsList() {
        return List.copyOf(getGrantedRoles().keySet());
    }

    /**
     * 获取角色编码。
     * 从角色明细读取授权编码，身份中的 roles 数组保存的是角色标识。
     */
    public static String[] getUserRoles() {
        return getGrantedRoles().values().stream().map(GrantedRoles::getCode).toArray(String[]::new);
    }

    /**
     * 判断当前执行人是否拥有指定角色。
     * 仅匹配可信角色映射中的完整编码，不使用角色名称或编号数组。
     */
    public static boolean hasRole(String code) {
        return null != code && !code.isBlank() && getGrantedRoles().values().stream()
                .filter(Objects::nonNull).anyMatch(role -> code.equals(role.getCode()));
    }

    /**
     * 判断当前业务范围的管理员资格。
     * 单体只认可零租户的系统管理员，平台和租户分别按各自的身份边界判断。
     */
    public static boolean isAdmin() {
        String mode = read(CurrentUser::getApplicationMode, null);
        boolean standalone = CommonConstant.MODE_STANDALONE.equalsIgnoreCase(mode)
                || CommonConstant.MODE_SINGLETON.equalsIgnoreCase(mode);
        return (standalone && getUserId() > 0L && 0L == getTenantId() && hasRole(CommonConstant.ADMIN_ROLE_NAME))
                || isPlatformAdmin() || isTenantAdmin();
    }

    /**
     * 判断平台管理员资格。
     * 仅平台模式下持有系统管理员角色的零租户账号可执行跨租户管理。
     */
    public static boolean isPlatformAdmin() {
        return getUserId() > 0L && 0L == getTenantId()
                && CommonConstant.MODE_PLATFORM.equalsIgnoreCase(current().getApplicationMode())
                && hasRole(CommonConstant.ADMIN_ROLE_NAME);
    }

    /**
     * 判断当前租户的管理员资格。
     * 仅业务租户内由认证组件核实的内置管理员角色有效，不授予平台能力。
     */
    public static boolean isTenantAdmin() {
        String mode = read(CurrentUser::getApplicationMode, null);
        boolean tenantMode = CommonConstant.MODE_PLATFORM.equalsIgnoreCase(mode)
                || CommonConstant.MODE_SAAS.equalsIgnoreCase(mode);
        return tenantMode && getUserId() > 0L && getTenantId() > 0L && hasRole(CommonConstant.TENANT_ADMIN_ROLE_NAME);
    }

    /**
     * 判断当前用户是否拥有平台能力。
     * 未绑定用户或未授予对应能力时拒绝。
     */
    public static boolean hasCapability(String capability) {
        CurrentUser user = currentOrNull();
        return null != capability && !capability.isBlank() && null != user
                && null != user.getCapabilities() && user.getCapabilities().contains(capability);
    }

    /**
     * 获取角色资源权限。
     * 未绑定用户或未加载资源映射时返回空映射。
     */
    public static Map<Long, List<Long>> getRolePermission() {
        Map<Long, List<Long>> permissions = read(CurrentUser::getRolePermissonMap, null);
        return permissions == null ? Map.of() : permissions;
    }
}

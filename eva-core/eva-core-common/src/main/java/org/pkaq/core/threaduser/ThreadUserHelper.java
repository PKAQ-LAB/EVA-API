package org.pkaq.core.threaduser;

import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.util.ArrayUtils;

import java.util.*;
import java.util.function.Function;

/**
 * 用户上下文工具类，用于在当前线程中获取用户信息
 *
 * @author PKAQ
 */
@Slf4j
public class ThreadUserHelper {
    /**
     * 当前请求已校验的身份，在绑定的执行范围内读取，不查询 Redis。
     */
    private static final ScopedValue<ThreadUser> userThreadLocal = ScopedValue.newInstance();

    /**
     * 获取当前登录用户
     * 直接访问当前作用域中绑定的请求身份。
     */
    public static ThreadUser getCurrentUser() {
        return userThreadLocal.get();
    }

    /**
     * 获取当前登录用户；未绑定用户上下文时返回 null。
     * 仅在身份已经绑定时取值，匿名调用返回空值。
     */
    public static ThreadUser getCurrentUserOrNull() {
        return userThreadLocal.isBound() ? userThreadLocal.get() : null;
    }

    /**
     * 在当前业务调用范围绑定可信身份，返回或抛出异常时自动解绑。
     * 在回调执行期间绑定身份，退出作用域时自动恢复。
     */
    public static void runWithUser(ThreadUser user, Runnable runnable) {
        ScopedValue.where(userThreadLocal, user).run(runnable);
    }

    // ====================== 工具方法 ======================

    /**
     * 安全获取用户字段，并记录未找到用户日志
     * 仅在用户身份已绑定时提取数据，未绑定时使用该类型的回退值。
     */
    private static <T> T safeGet(Function<ThreadUser, T> extractor, String fieldName) {
        // 仅从已绑定的请求身份提取用户属性
        if (userThreadLocal.isBound()) {
            return extractor.apply(userThreadLocal.get());
        } else {
            log.warn("获取用户【{}】失败：当前线程中没有用户信息", fieldName);
            return null;
        }
    }

    /**
     * 安全获取长整数。
     * 仅在用户身份已绑定时提取数据，未绑定时使用该类型的回退值。
     */
    private static Long safeGetLong(Function<ThreadUser, Long> extractor, String fieldName) {
        // 身份存在时才读取数字标识
        if (userThreadLocal.isBound()) {
            return extractor.apply(userThreadLocal.get());
        } else {
            log.warn("获取用户【{}】失败：当前线程中没有用户信息", fieldName);
            return -1L;
        }
    }

    /**
     * 安全获取字符串类型字段，默认返回空字符串
     * 仅在用户身份已绑定时提取数据，未绑定时使用该类型的回退值。
     */
    private static String safeGetString(Function<ThreadUser, String> extractor) {
        // 从有效作用域提取文本，避免匿名线程访问未绑定值
        if (userThreadLocal.isBound()) {
            return extractor.apply(userThreadLocal.get());
        } else {
            log.warn("获取用户失败：当前线程中没有用户信息");
            return "";
        }
    }

    /**
     * 安全获取字符串数组字段，默认返回空数组
     * 仅在用户身份已绑定时提取数据，未绑定时使用该类型的回退值。
     */
    private static String[] safeGetStringArray(Function<ThreadUser, String[]> extractor) {
        // 有请求身份时才展开用户的多值属性
        if (userThreadLocal.isBound()) {
            return extractor.apply(userThreadLocal.get());
        } else {
            log.warn("获取用户失败：当前线程中没有用户信息");
            return new String[0];
        }
    }

    /**
     * 安全获取 Map<String, GrantedRoles>
     * 仅在用户身份已绑定时提取数据，未绑定时使用该类型的回退值。
     */
    private static Map<Long, ThreadUser.GrantedRoles> safeGetRolesMap() {
        // 只使用当前身份持有的授权角色映射
        if (userThreadLocal.isBound()) {
            return userThreadLocal.get().getRolesMap();
        } else {
            log.warn("获取用户角色失败：当前线程中没有用户信息");
            return Collections.emptyMap();
        }
    }

    // ====================== 用户基础信息 ======================

    /**
     * 获取用户ID，找不到返回 null
     * 通过请求作用域内的 getUserId 取值，不额外访问会话存储。
     */
    public static long getUserId() {
        return safeGetLong(ThreadUser::getUserId, "用户ID");
    }

    /**
     * 获取用户名，找不到返回 null
     * 通过请求作用域内的 getName 取值，不额外访问会话存储。
     */
    public static String getUserName() {
        return safeGet(ThreadUser::getName, "用户名");
    }

    /**
     * 获取账号
     * 通过请求作用域内的 getAccount 取值，不额外访问会话存储。
     */
    public static String getAccount() {
        return safeGet(ThreadUser::getAccount, "账号");
    }

    /**
     * 获取手机号
     * 通过请求作用域内的 getTel 取值，不额外访问会话存储。
     */
    public static String getTel() {
        return safeGet(ThreadUser::getTel, "手机号");
    }

    /**
     * 获取租户ID
     * 通过请求作用域内的 getTenantId 取值，不额外访问会话存储。
     */
    public static long getTenantId() {
        return safeGetLong(ThreadUser::getTenantId, "租户id");
    }

    /**
     * 获取租户编码
     * 通过请求作用域内的 getTenantCode 取值，不额外访问会话存储。
     */
    public static String getTenantCode() {
        return safeGetString(ThreadUser::getTenantCode);
    }

    /**
     * 获取部门ID
     * 通过请求作用域内的 getDeptId 取值，不额外访问会话存储。
     */
    public static long getOrgId() {
        return safeGetLong(ThreadUser::getDeptId, "部门id");
    }

    /**
     * 获取岗位ID
     * 通过请求作用域内的 getPostId 取值，不额外访问会话存储。
     */
    public static long getPostId() {
        return safeGetLong(ThreadUser::getPostId, "岗位id");
    }

    // ====================== 角色与权限相关 ======================

    /**
     * 获取用户角色编码数组，找不到返回空数组
     * 从已经绑定的角色映射中提取角色信息，无授权时返回空数组。
     */
    public static String[] getUserRoles() {
        return safeGetStringArray(user -> {
            Map<Long, ThreadUser.GrantedRoles> rolesMap = user.getRolesMap();

            // 没有角色时返回空数组，避免调用方处理空引用
            if (rolesMap == null || rolesMap.isEmpty()) {
                return new String[0];
            }
            return rolesMap.values().stream()
                    .map(ThreadUser.GrantedRoles::getCode)
                    .toArray(String[]::new);
        });
    }

    /**
     * 获取用户角色 Map
     * 将当前身份的授权角色映射为上层使用的集合。
     */
    public static Map<Long, ThreadUser.GrantedRoles> getUsetGrantedRoles() {
        return safeGetRolesMap();
    }

    /**
     * 获取用户角色列表
     * 从请求身份提取已授予的角色明细。
     */
    public static List<ThreadUser.GrantedRoles> getUsetGrantedRoleList() {
        return new ArrayList<>(getUsetGrantedRoles().values());
    }

    /**
     * 获取角色ID列表
     * 提取授权角色标识，供后续权限匹配使用。
     */
    public static List<Long> getRoleIdsList() {
        return Optional.ofNullable(getUsetGrantedRoles())
                .map(Map::keySet)
                .map(List::copyOf)
                .orElse(Collections.emptyList());
    }

    /**
     * 判断是否是管理员
     * 使用当前登录身份的角色信息判断管理员资格。
     */
    public static boolean isAdmin() {
        String[] roles = getUserRoles();
        return roles != null && ArrayUtils.contains(roles, CommonConstant.ADMIN_ROLE_NAME);
    }

    /**
     * 判断当前用户是否具备指定平台能力。
     * 根据当前身份拥有的能力集合判断目标功能是否可用。
     */
    public static boolean hasCapability(String capability) {
        ThreadUser user = getCurrentUserOrNull();
        return user != null && user.getCapabilities() != null && user.getCapabilities().contains(capability);
    }

    // ====================== 模块信息 ======================

    /**
     * 当前用户操作的模块ID
     * 通过请求作用域内的 getModuleId 取值，不额外访问会话存储。
     */
    public static long getMid() {
        return safeGet(ThreadUser::getModuleId, "模块id");
    }

    /**
     * 当前用户操作的模块编码
     * 通过请求作用域内的 getModuleCode 取值，不额外访问会话存储。
     */
    public static String getMcode() {
        return safeGetString(ThreadUser::getModuleCode);
    }

    /**
     * 获取角色权限映射表
     * 在已绑定用户的作用域中读取角色授权信息。
     */
    public static Map<Long, List<Long>> getRolePermission() {
        // 在请求作用域存在时读取登录身份
        if (userThreadLocal.isBound()) {
            return userThreadLocal.get().getRolePermissonMap();
        } else {
            log.warn("获取用户失败：当前线程中没有用户信息");
            return Collections.emptyMap();
        }
    }

    // ====================== 设备 & 版本 ======================

    /**
     * 当前用户的设备类型
     * 通过请求作用域内的 getDevice 取值，不额外访问会话存储。
     */
    public static String getDevice() {
        return safeGetString(ThreadUser::getDevice);
    }

    /**
     * 当前用户的应用版本
     * 通过请求作用域内的 getVersion 取值，不额外访问会话存储。
     */
    public static String getVersion() {
        return safeGetString(ThreadUser::getVersion);
    }
}

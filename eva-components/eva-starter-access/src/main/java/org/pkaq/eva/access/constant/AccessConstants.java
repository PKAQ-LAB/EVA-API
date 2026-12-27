package org.pkaq.eva.access.constant;

import lombok.experimental.UtilityClass;

/**
 * 身份、部署模式与内置角色编码。
 */
@UtilityClass
public class AccessConstants {
    // 授权角色的统一前缀
    public static final String AUTH_PREFIX = "ROLE_";
    // 单体模式
    public static final String MODE_STANDALONE = "standalone";
    // 平台模式
    public static final String MODE_PLATFORM = "platform";
    // 租户模式
    public static final String MODE_SAAS = "saas";
    // 兼容旧版单体配置
    public static final String MODE_SINGLETON = "singleton";
    // 系统管理员授权编码
    public static final String ADMIN_ROLE_NAME = "ROLE_ADMIN";
    // 租户私有库的管理员授权编码
    public static final String TENANT_ADMIN_ROLE_NAME = "ROLE_TENANT_ADMIN";
    // 用户信息字符串常量
    public static final String USER_KEY = "user_info";
}

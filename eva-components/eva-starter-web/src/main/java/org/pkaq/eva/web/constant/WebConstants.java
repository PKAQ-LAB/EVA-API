package org.pkaq.eva.web.constant;

import lombok.experimental.UtilityClass;

/**
 * 网关和客户端的请求头约定。
 */
@UtilityClass
public class WebConstants {
    // 网关转发后下发的用户信息请求头
    public static final String X_CLIENT_TOKEN_USER = "x-client-token-user";
    // 网关转发后下发的权限信息请求头
    public static final String X_CLIENT_TOKEN_ROLES = "x-client-token-roles";
    // 网关加入的请求头
    public static final String X_GATEWAY_HEADER = "x-request";
    // 网关加入的请求串
    public static final String X_GATEWAY_VALUE = "eva-gateway-request";
    // 请求来源设备类型
    public static final String DEVICE = "device";
    // 请求来源版本号
    public static final String VERSION = "version";
    // 用户操作的模块id请求头
    public static final String MODULE_ID = "mid";
    // 用户操作的模块code请求头
    public static final String MODULE_CODE = "mcode";
}

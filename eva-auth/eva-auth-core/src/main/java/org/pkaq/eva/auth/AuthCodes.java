package org.pkaq.eva.auth;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义登录、退出、认证失效与授权校验的业务响应码。
 * @author PKAQ
 */
@Getter
@AllArgsConstructor
public enum AuthCodes implements BizAssert {
    LOGIN_FAILED("登录失败", "0x00200-00001"),
    ACCOUNT_OR_PWD_ERROR("用户名或密码错误", "0x00200-00002"),
    ACCOUNT_LOCKED("账号已锁定", "0x00200-00003"),
    LOGIN_ERROR("登录失败，请检查登录信息后重试", "0x00200-00004"),
    LOGIN_EXPIRED("未登录或登录已失效，请重新登录", "0x00200-00005"),
    PERMISSION_EXPIRED("用户权限不足，请联系管理员", "0x00200-00006"),
    LOGIN_FAIL_COUNT_LOCKED("登录失败次数过多，请在 {0} 分钟后重试", "0x00200-00007"),
    LOGIN_CAPTCHA_FAIL("验证码校验失败，请重试", "0x00200-00008"),
    LOGIN_REPLACED("账号已在别处登录，当前登录已失效", "0x00200-00009"),
    LOGIN_TENANT_AUTH_EXPIRED("当前授权已失效", "0x00200-00010"),

    OPENAPI_INVALID_TIMESTAMP_FORMAT("无效的时间戳格式", "0x00201-00001"),
    OPENAPI_APP_KEY_NOT_FOUND("AppKey未找到", "0x00201-00002"),
    OPENAPI_INVALID_OR_EXPIRED_APP_KEY("无效或过期的AppKey", "0x00201-00003"),
    OPENAPI_INVALID_SIGNATURE("无效的签名", "0x00201-00004"),
    OPENAPI_NO_PERMISSION("无权限访问此API", "0x00201-00005"),
    OPENAPI_AUTHENTICATION_FAILED("认证失败", "0x00201-00006"),
    OPENAPI_UNEXPECTED_AUTH_ERROR("认证异常错误", "0x00201-00007"),
    OPENAPI_TIMESTAMP_OUT_OF_TOLERANCE("时间戳超出容忍范围", "0x00201-00008"),
    OPENAPI_SIGNATURE_GENERATION_FAILED("生成签名失败", "0x00201-00009"),
    OPENAPI_REQUEST_ERROR("请求资源无法访问", "0x00201-00010"),
    PERM_VER_CHANGED("权限已变更，请重新登录", "0x00200-00011"),
    RESOURCE_FORBIDDEN("无权访问该资源", "0x00200-00012"),
    SESSION_UNAVAILABLE("暂时无法确认登录状态，请稍后重试", "0x00200-00013"),
    REGISTRATION_DISABLED("自助注册未开启", "0x00202-00001"),
    REGISTRATION_INVALID_ACCOUNT("账号长度为 3 至 64 个字符，首位须为英文字母或数字，其余可用英文字母、数字、下划线、英文句点或连字符", "0x00202-00002"),
    REGISTRATION_INVALID_PASSWORD("密码至少 8 个字符，最多 72 个 UTF-8 字节，不能全为空白或包含控制字符", "0x00202-00003"),
    REGISTRATION_DUPLICATE_ACCOUNT("账号已存在", "0x00202-00004"),
    REGISTRATION_INVALID_NICKNAME("昵称最多 64 个字符，且不能包含控制字符", "0x00202-00005"),

    // 登录结果及令牌状态
    LOGIN_SUCCESS("登录成功，欢迎回来", "0x00203-00001"),
    LOGIN_SUCCESS_WELCOME("登录成功，欢迎回来 [{0}]", "0x00203-00002"),
    LOGINOUT_SUCCESS("已退出登录", "0x00203-00003"),
    LOGIN_WARNING_CONTINUE("该用户已登录", "0x00203-00004"),
    TOKEN_NOT_VERIFY("无法确认登录身份，请重新登录", "0x00203-00005");

    // 业务提示消息模板
    private final String msg;

    // 业务响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix = "auth";
}

package org.pkaq.core.auth;

import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义登录、退出、认证失效与授权校验的业务响应码。
 * @author PKAQ
 */
@Getter
public enum AuthCodes implements BizAssert {
    LOGIN_FAILED("登录失败", "0x000-00000"),
    ACCOUNT_OR_PWD_ERROR("用户名或密码错误", "0x000-00001"),
    ACCOUNT_LOCKED("用户已经被锁定", "0x000-00003"),
    LOGIN_ERROR("登录遇到未知错误: [{0}]", "0x000-00004"),
    LOGIN_EXPIRED("未登录或登录已失效, 请重新登录", "0x000-00005"),
    PERMISSION_EXPIRED("用户权限不足，请联系管理员", "0x000-00006"),
    LOGIN_FAIL_COUNT_LOCKED("登录验证失败次数过多，请[{0}]分钟后再试", "0x000-00007"),
    LOGIN_CAPTCHA_FAIL("验证码失败，请重试", "0x000-00008"),
    LOGIN_REPLACED("您的账号在另一个地点登录, 您已被迫下线", "0x000-00011"),
    LOGIN_TENANT_AUTH_EXPIRED("当前授权已失效", "0x000-00012"),

    OPENAPI_INVALID_TIMESTAMP_FORMAT("无效的时间戳格式", "0x000-00013"),
    OPENAPI_APP_KEY_NOT_FOUND("AppKey未找到", "0x000-00014"),
    OPENAPI_INVALID_OR_EXPIRED_APP_KEY("无效或过期的AppKey", "0x000-00015"),
    OPENAPI_INVALID_SIGNATURE("无效的签名", "0x000-00016"),
    OPENAPI_NO_PERMISSION("无权限访问此API", "0x000-00017"),
    OPENAPI_AUTHENTICATION_FAILED("认证失败", "0x000-00018"),
    OPENAPI_UNEXPECTED_AUTH_ERROR("认证异常错误", "0x000-00019"),
    OPENAPI_TIMESTAMP_OUT_OF_TOLERANCE("时间戳超出容忍范围", "0x000-00020"),
    OPENAPI_SIGNATURE_GENERATION_FAILED("生成签名失败", "0x000-00021"),
    OPENAPI_REQUEST_ERROR("请求资源无法访问", "0x000-00022"),
    PERM_VER_CHANGED("权限已变更，请重新登录", "0x000-00023"),
    RESOURCE_FORBIDDEN("无权访问该资源", "0x000-00024"),
    REGISTRATION_DISABLED("自助注册未开启", "0x000-00025"),
    REGISTRATION_INVALID_ACCOUNT("账号必须为3至64位字母数字或下划线、点、连字符", "0x000-00026"),
    REGISTRATION_INVALID_PASSWORD("密码至少8个字符且UTF8编码不超过72字节，不得包含控制字符", "0x000-00027"),
    REGISTRATION_DUPLICATE_ACCOUNT("账号已存在", "0x000-00028"),
    REGISTRATION_INVALID_NICKNAME("昵称不超过64个字符且不得包含控制字符", "0x000-00029"),

    // 已发布的登录与令牌消息沿用原国际化资源键
    LOGIN_SUCCESS("登录成功，欢迎回来", "0001", "common"),
    LOGIN_SUCCESS_WELCOME("登录成功，欢迎回来 [{0}]", "0003", "common"),
    LOGINOUT_SUCCESS("已经成功退出登录", "0005", "common"),
    LOGIN_WARNING_CONTINUE("该用户已登录", "0014", "common"),
    TOKEN_NOT_VERIFY("Token校验异常", "4000", "common");

    // 业务提示消息模板
    @Getter
    private final String msg;

    // 业务响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix;

    /**
     * 保存业务错误的对外定义。
     * 将提示文本与稳定错误码配对，供异常处理和国际化使用。
     */
    AuthCodes(String msg, String code) {
        this(msg, code, "auth");
    }

    /**
     * 保存认证响应码及其国际化前缀。
     * 为迁移的消息保留原有资源键，已有认证码继续使用认证模块的资源。
     */
    AuthCodes(String msg, String code, String prefix) {
        this.msg = msg;
        this.code = code;
        this.prefix = prefix;
    }
}

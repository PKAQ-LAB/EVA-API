package org.pkaq.eva.auth.session.authentication.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionRecord;

/**
 * 会话元数据可用于端侧协调；仅原生通道成功签发时才返回凭据。
 * @author PKAQ
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginSuccessVo(
        // 登录用户资料
        @JsonProperty("user_info") LoginUserInfoVo userInfo,
        // 会话凭据轮换代次
        int generation,
        // 下次应轮换凭据的时间戳
        BigInteger rotateAt,
        // 原生端会话凭据
        @JsonProperty("session_token") String sessionToken) {
    /**
     * 状态查询与浏览器响应始终省略秘密。
     * 从有效会话提取用户资料及轮换信息。
     */
    public static LoginSuccessVo state(SessionRecord session) {
        return new LoginSuccessVo(session.profile().user(), Math.toIntExact(session.generation()), BigInteger.valueOf(session.rotateAt()), null);
    }

    /**
     * 仅新签发的原生凭据放入响应体。
     * 按客户端通道决定是否在响应中交付会话标识。
     */
    public static LoginSuccessVo issued(SessionDecision decision, boolean nativeChannel) {
        var session = decision.session();
        String value = nativeChannel && decision.issued() != null ? decision.issued().wireValue() : null;
        return new LoginSuccessVo(session.profile().user(), Math.toIntExact(session.generation()), BigInteger.valueOf(session.rotateAt()), value);
    }

    /**
     * 防止日志输出原生凭据。
     * 限制诊断文本包含的字段，避免泄漏认证凭据。
     */
    @Override
    public String toString() {
        return "LoginSuccessVo[generation=" + generation + "]";
    }
}

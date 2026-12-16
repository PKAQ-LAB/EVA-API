package org.pkaq.core.auth.authentication.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;
import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionRecord;

/**
 * 会话元数据可用于端侧协调；仅原生通道成功签发时才返回凭据。
 * @author PKAQ
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginSuccessVo(@JsonProperty("user_info") LoginUserInfoVo userInfo,
                             int generation,
                             BigInteger rotateAt, @JsonProperty("session_token") String sessionToken) {
    /** 状态查询与浏览器响应始终省略秘密。 */
    public static LoginSuccessVo state(SessionRecord session) {
        return new LoginSuccessVo(session.profile().user(), Math.toIntExact(session.generation()), BigInteger.valueOf(session.rotateAt()), null);
    }

    /** 仅新签发的原生凭据放入响应体。 */
    public static LoginSuccessVo issued(SessionDecision decision, boolean nativeChannel) {
        var session = decision.session();
        String value = nativeChannel && decision.issued() != null ? decision.issued().wireValue() : null;
        return new LoginSuccessVo(session.profile().user(), Math.toIntExact(session.generation()), BigInteger.valueOf(session.rotateAt()), value);
    }

    /** 防止日志输出原生凭据。 */
    @Override
    public String toString() {
        return "LoginSuccessVo[generation=" + generation + "]";
    }
}

package org.pkaq.eva.auth.jwt.authentication.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.ToString;
import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;

/**
 * 登录成功响应
 *
 * @author PKAQ
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
public class LoginSuccessVo {
    // 登录用户资料
    @JsonProperty("user_info")
    private LoginUserInfoVo userInfo;

    // 访问令牌
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("access_token")
    private String accessToken;

    // 刷新令牌
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("refresh_token")
    private String refreshToken;
}

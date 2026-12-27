package org.pkaq.eva.auth.authentication.bo;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.ToString;
import org.pkaq.eva.core.mvc.bo.Bo;

@Schema(description = "自助注册普通账号所需的登录资料")
@Data
public class RegistrationBo implements Bo {
    @Schema(description = "登录账号")
    private String account;

    @Schema(description = "注册密码，仅用于提交", accessMode = Schema.AccessMode.WRITE_ONLY)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    private String password;

    @Schema(description = "用户昵称")
    private String nickName;

    /**
     * 拒绝全部未声明字段，异常不包含字段值或凭据。
     * 阻止调用方夹带角色或管理属性绕过账号创建规则。
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("注册仅允许账号、密码和昵称字段");
    }
}

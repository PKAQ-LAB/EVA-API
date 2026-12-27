package org.pkaq.eva.sys.user.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * 接收账号密码变更操作的参数。
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(title = "用户创建Bo")
public class RePwdBo implements Bo {
    // 乐观锁版本号
    private int revision;

    @Schema(description = "原始密码")
    @NotBlank(message = "{sys.user.oldpwd.required}")
    private String originPassword;

    @Schema(description = "新密码")
    @NotBlank(message = "{sys.user.newpwd.required}")
    private String newPassword;
}

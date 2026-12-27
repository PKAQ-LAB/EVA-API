package org.pkaq.eva.sys.user.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * 提供用户资料唯一性检查所需的输入。
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(title = "账户编码唯一校验Bo")
public class UserCheckBo implements Bo {

    @Schema(description = "ID")
    private Long id;

    @Schema(description = "编号")
    private String code;

    @Schema(description = "账号")
    private String account;
}

package org.pkaq.eva.core.mvc.bo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 携带当前记录主键和待检查的业务编码。
 * @author PKAQ
 */
@Data
public class IdCodeBo implements Bo {
    // 记录主键
    private Long id;

    // 业务编码
    @NotBlank(message = "{common.code.required}")
    private String code;
}

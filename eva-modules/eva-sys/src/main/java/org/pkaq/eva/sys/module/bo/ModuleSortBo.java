package org.pkaq.eva.sys.module.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * @author PKAQ
 */

/**
 * 模块排序业务参数。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(title = "模块顺序调整Bo")
public class ModuleSortBo implements Bo {

    // 菜单模块 ID
    private Long id;

    @Schema(description = "旧的顺序")
    private int oldSort;

    @Schema(description = "新的顺序")
    private int newSort;
}

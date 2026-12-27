package org.pkaq.eva.sys.organization.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * 组织顺序调整 BO（同级拖拽）
 *
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Schema(title = "组织顺序调整Bo")
public class OrganizationSortBo implements Bo {

    @Schema(description = "记录ID")
    private Long id;

    @Schema(description = "旧的顺序")
    private int oldSort;

    @Schema(description = "新的顺序")
    private int newSort;
}

package org.pkaq.eva.sys.role.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * 角色模块关系表
 *
 * @author PKAQ
 */
@Data
@Schema(title = "角色模块关系")
public class RoleResourceRefBo implements Bo {

    @Schema(description = "角色ID")
    private Long roleId;

    @Schema(description = "资源ID")
    private List<Long> resourceId;

}

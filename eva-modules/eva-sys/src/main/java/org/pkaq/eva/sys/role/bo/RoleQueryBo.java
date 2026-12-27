package org.pkaq.eva.sys.role.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.PageBo;

/**
 * 封装角色列表的筛选条件。
 * @author PKAQ
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Schema(title = "角色管理列表查询 bo")
public class RoleQueryBo extends PageBo {
    @Schema(description = "编码")
    private String code;

    @Schema(description = "名称")
    private String name;
}

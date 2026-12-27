package org.pkaq.eva.sys.role.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.StdBo;

/**
 * 接收角色的新增或编辑内容及数据范围配置。
 * @author PKAQ
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Schema(title = "角色管理AOE bo")
public class RoleAoeBo extends StdBo {
    @Schema(description = "指定岗位数据范围，省略表示保留原配置")
    private java.util.List<Long> dataPostIds;

    @Schema(description = "编码")
    private String code;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "数据权限范围，字典类型 DATA_SCOPE")
    private String dataScope;

    @Schema(description = "自定义数据权限组织 ID，多个 ID 使用英文逗号分隔")
    private String dataOrgIds;
}

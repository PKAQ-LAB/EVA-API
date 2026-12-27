package org.pkaq.eva.sys.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.vo.StdVo;

/**
 * 返回角色基础资料及当前数据范围。
 * @author PKAQ
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Schema(title = "角色詳情VO")
public class RoleDetailVo extends StdVo {
    @Schema(description = "指定岗位数据范围")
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

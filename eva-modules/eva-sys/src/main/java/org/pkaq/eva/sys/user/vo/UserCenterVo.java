package org.pkaq.eva.sys.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.vo.StdVo;

/**
 * 展示当前登录用户的个人中心资料。
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class UserCenterVo extends StdVo {

    @Schema(description = "权限分组名称")
    private String group;

    @Schema(description = "消息数目")
    private int notifyCount = 12;

    @Schema(description = "个人标签")
    private List<Map<String, String>> tags;
}

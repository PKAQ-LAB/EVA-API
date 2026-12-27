package org.pkaq.eva.sys.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;
import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.sys.user.vo.UserSimpleVo;

/**
 * 展示角色与用户的授权关系。
 * @author PKAQ
 */
@Data
@Schema(title = "角色持有的资源VO")
public class RoleGrantedUserVo implements Vo {
    @Schema(description = "用户集合")
    private List<UserSimpleVo> users;

    @Schema(description = "选中的用户集合")
    private Set<Long> checkedUser;
}

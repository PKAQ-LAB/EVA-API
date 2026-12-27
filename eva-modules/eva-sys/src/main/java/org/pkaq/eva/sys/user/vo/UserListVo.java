package org.pkaq.eva.sys.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.Date;
import java.util.List;
import lombok.Data;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 用户管理实体类
 *
 * @author PKAQ
 */
@Data
@Schema(title = "用户管理列表Vo")
public class UserListVo implements Vo {

    @Schema(description = "ID")
    private Long id;

    @Schema(description = "编号")
    private String code;

    @Schema(description = "电话")
    private String tel;

    @Schema(description = "閭")
    private String email;

    @Schema(description = "璐﹀彿")
    private String account;

    @Schema(description = "用户头像")
    private String avatar;

    @Schema(description = "濮撳悕")
    private String name;

    @Schema(description = "鏄电О")
    private String nickName;

    @Schema(description = "最后登录 IP")
    private String lastIp;

    @Schema(description = "最后登录时间")
    private Date lastLogin;

    @Schema(description = "所属岗位")
    private List<Long> postId;

    @Schema(description = "所属部门")
    private Long deptId;

    @Schema(description = "是否锁定：0-正常，1-已锁定，9999-只读")
    private FrozenEnumm frozen;

}

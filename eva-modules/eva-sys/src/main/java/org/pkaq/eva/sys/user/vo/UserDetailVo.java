package org.pkaq.eva.sys.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.sql.Date;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.vo.StdVo;

/**
 * 汇总用户资料及已授予角色，供详情页读取。
 * @author PKAQ
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Schema(title = "用户管理详情Vo")
public class UserDetailVo extends StdVo {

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

    @Schema(description = "所属岗位 ID")
    private List<Long> postId = new ArrayList<>();

    @Schema(description = "所属部门")
    private Long deptId;

    @Schema(description = "用户拥有的角色")
    private List<Long> roleIds = new ArrayList<>();

    @Schema(description = "当前操作者可读取的已授角色摘要，缺项不修改原角色关系")
    private List<AssignedRoleSummaryVo> assignedRoles = new ArrayList<>();

}

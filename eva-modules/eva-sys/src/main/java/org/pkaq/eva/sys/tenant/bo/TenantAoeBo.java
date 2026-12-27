package org.pkaq.eva.sys.tenant.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Date;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.StdBo;
import org.pkaq.eva.sys.tenant.util.TenantCodeRules;

/**
 * 租户管理-详情-请求参数
 *
 * @author PKAQ
 */
@Schema(description = "租户管理-详情-请求参数")
@Data
@EqualsAndHashCode(callSuper = false)
public class TenantAoeBo extends StdBo {

    @Schema(description = "租户名称")
    @Size(max = 40, message = "{validate.length.max}")
    @NotBlank
    private String name;

    @Schema(description = "不可更改且不可复用的租户编码，首字符为小写字母，其余为小写字母、数字、下划线，最长6字符")
    @Size(max = 6, message = "{validate.length.max}")
    @Pattern(regexp = TenantCodeRules.CODE_PATTERN, message = "{sys.tenant.code.invalid}")
    @NotBlank
    private String code;

    @Schema(description = "租户类型")
    @Size(max = 6, message = "{validate.length.max}")
    @NotBlank
    private String type;

    @Schema(description = "全称")
    @Size(max = 60, message = "{validate.length.max}")
    @NotBlank
    private String fullName;

    @Schema(description = "证件类型")
    @Size(max = 6, message = "{validate.length.max}")
    @NotBlank
    private String cardType;

    @Schema(description = "证件号")
    @Size(max = 30, message = "{validate.length.max}")
    @NotBlank
    private String cardNo;

    @Schema(description = "联系人")
    @Size(max = 40, message = "{validate.length.max}")
    @NotBlank
    private String contactName;

    @Schema(description = "联系方式")
    @Size(max = 16, message = "{validate.length.max}")
    @NotBlank
    private String contactTel;

    @Schema(description = "授权用户数")
    private int authUserCount;

    @Schema(description = "到期时间")
    @NotNull
    private Date expirationDate;

    @Schema(description = "租户管理员账号")
    @NotNull
    private String adminAccount;

    @Schema(description = "租户管理员密码")
    private String adminPass;

    @Schema(description = "租户授权资源ID集合")
    private List<Long> resourceIds;

    @Schema(description = "租户获授的平台角色模板ID集合")
    private List<Long> roleIds;

    @Schema(description = "租户获授的套餐ID集合")
    private List<Long> packageIds;
}

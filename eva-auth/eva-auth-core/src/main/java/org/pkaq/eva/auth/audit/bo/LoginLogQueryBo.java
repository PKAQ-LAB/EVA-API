package org.pkaq.eva.auth.audit.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.PageBo;

/**
 * 登录日志查询参数
 *
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "登录日志查询参数")
public class LoginLogQueryBo extends PageBo {

    @Schema(description = "目标租户ID，仅平台管理员可用")
    private Long targetTenantId;

    @Schema(description = "登录账号")
    private String account;

    @Schema(description = "登录时的用户姓名，按子串匹配")
    private String userName;

    @Schema(description = "是否登录成功")
    private Boolean success;

    @Schema(description = "登录会话ID")
    private String sessionId;

    @Schema(description = "IP地址")
    private String ip;

    @Schema(description = "风险标记")
    private String riskFlag;

    @Schema(description = "开始时间")
    private LocalDateTime begin;

    @Schema(description = "结束时间")
    private LocalDateTime end;
}

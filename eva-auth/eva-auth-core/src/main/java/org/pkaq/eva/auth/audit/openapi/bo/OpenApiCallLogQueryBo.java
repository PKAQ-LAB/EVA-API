package org.pkaq.eva.auth.audit.openapi.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.PageBo;

/**
 * OpenAPI调用日志查询参数。
 *
 * @author PKAQ
 */
@Schema(description = "OpenAPI调用日志查询参数")
@Data
@EqualsAndHashCode(callSuper = false)
public class OpenApiCallLogQueryBo extends PageBo {

    @Schema(description = "AppKey")
    private String appKey;

    @Schema(description = "应用名称")
    private String appName;

    @Schema(description = "请求路径")
    private String requestPath;

    @Schema(description = "是否成功")
    private Boolean success;

    @Schema(description = "开始时间")
    private LocalDateTime begin;

    @Schema(description = "结束时间")
    private LocalDateTime end;
}

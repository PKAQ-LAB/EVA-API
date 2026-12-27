package org.pkaq.eva.auth.audit.openapi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * OpenAPI调用日志视图对象。
 *
 * @author PKAQ
 */
@Schema(description = "OpenAPI调用日志视图对象")
@Data
public class OpenApiCallLogVo implements Vo {
    // 开放接口调用日志 ID
    private Long id;

    // 调用方应用标识
    private String appKey;

    // 调用方应用名称
    private String appName;

    // 实际请求路径
    private String requestPath;

    // HTTP 请求方法
    private String requestMethod;

    // HTTP 响应状态码
    private Integer statusCode;

    // 业务处理是否成功
    private Boolean success;

    // 操作耗时
    private Long spendTime;

    // 客户端 IP 地址
    private String ip;

    // 调用失败信息
    private String errorMsg;

    // 创建时间
    private LocalDateTime utcCreate;
}

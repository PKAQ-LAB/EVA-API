package org.pkaq.core.auth.adapter.mybatis.audit.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.core.mybatis.mvc.entity.StdEntity;

/**
 * OpenAPI调用日志实体。
 *
 * @author PKAQ
 */
@Data
@Alias("openApiCallLogEntity")
@TableName("API_CALL_LOG")
@EqualsAndHashCode(callSuper = true)
public class OpenApiCallLogEntity extends StdEntity {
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
}

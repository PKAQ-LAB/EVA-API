package org.pkaq.eva.web.advice;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.core.advice.ExceptionInfo;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.core.util.date.DateUtils;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 统一异常处理
 * @author PKAQ
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class ExceptionAdvice {
    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    /**
     * hibernate validator参数校验失败时抛出的异常
     * // 处理方法参数上的 @Validated（如 service 层方法）
     *
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(ConstraintViolationException.class)
    public Response<Object> handleViolationException(ConstraintViolationException e) {
        log.warn("参数校验失败", e);

        Set<ConstraintViolation<?>> violations = e.getConstraintViolations();
        StringBuilder message = new StringBuilder();

        // 逐条收集违反参数约束的原因
        for (ConstraintViolation<?> item : violations) {
            message.append(item.getMessage());
        }
        return Response.failure(CommonCodes.PARAM_TYPE_ERROR.getCode(), message.toString());
    }

    /**
     * hibernate validator参数校验失败时抛出的异常
     * // 处理 @Valid + @RequestBody 参数校验异常
     *
     */

    /**
     * 处理方法参数检查异常。
     * 汇总方法参数的校验错误并返回客户端可识别的失败信息。
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Response<Object> handleMethodParamCheckException(MethodArgumentNotValidException e) {

        log.warn("参数校验失败", e);

        return Response.failure(CommonCodes.PARAM_TYPE_ERROR.getCode(), e.getBindingResult().getFieldError().getDefaultMessage());
    }

    /**
     * 400 - spring参数绑定校验错误
     * // 处理 @Valid + 表单对象（@ModelAttribute）验证异常
     *
     * @param e 异常类型
     * @return Response
     */
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(BindException.class)
    public Response<Object> handleBindException(BindException e) {
        log.warn("请求参数绑定失败", e);

        StringBuilder errorMsg = new StringBuilder();
        e.getAllErrors().forEach(
                x -> errorMsg.append(x.getDefaultMessage()).append(",")
        );
        return Response.failure(CommonCodes.SERVER_ERROR.getCode(), errorMsg.toString());
    }

    /**
     * 记录业务异常并发布异常摘要。
     * 业务失败仍返回 HTTP 200 和原业务码，异常详情仅在服务端记录。
     *
     * @param e 异常类型
     * @return Response
     */
    @ResponseStatus(HttpStatus.OK)
    @ExceptionHandler(BizException.class)
    public Response<Object> handleBindException(BizException e) {
        String msg = StringUtils.defaultIfBlank(e.getMessage(), e.getEstr());
        log.error("业务异常: {}", msg, e);

        publishExceptionInfo(e);

        // 兼容下游自定义业务异常，阻止原始异常作为响应数据被序列化。
        Object data = e.getData();

        // 原因链只能保留在日志，不能作为响应数据回传。
        if (data instanceof Throwable) {
            data = null;
        }

        // 异常未关联业务码时使用通用错误响应
        if (null == e.getBizCode()) {
            return Response.failure(CommonCodes.OPERATE_FAILED.getCode(), e.getMessage(), data, e.getArgs());
        } else {
            return Response.failure(e.getBizCode(), data, e.getArgs());
        }
    }

    /**
     * 500 - Internal Server Error.
     * 识别异常类型并生成统一错误响应。
     *
     * @param e 异常类型
     * @return Response
     */
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(Exception.class)
    public Response<Object> handleException(Exception e) {
        log.error("服务运行异常", e);

        publishExceptionInfo(e);

        return Response.failure(CommonCodes.SERVER_ERROR);
    }

    /**
     * 发布异常元数据事件
     * Spring 4.2+ 支持直接发布 POJO，监听器通过 @EventListener(ExceptionInfo.class) 接收
     * IP和请求参数由 eva-web 的 ErrorLogEnricher 补充
     */
    private void publishExceptionInfo(Exception e) {
        try {
            StackTraceElement ste = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;

            var info = new ExceptionInfo()
                    .setRequestTime(DateUtils.now())
                    .setClassName(ste != null ? ste.getClassName() : "")
                    .setMethod(ste != null ? ste.getMethodName() : "")
                    .setExceptionType(e.getClass().getName())
                    .setSummary(StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()))
                    .setTraceId(StringUtils.defaultIfBlank(MDC.get("traceId"), MDC.get("trace_id")))
                    .setLoginUser(safeGetUserName())
                    .setTenantId(safeGetTenantId());

            eventPublisher.publishEvent(info);
        } catch (Exception ignored) {
            // 发布异常事件失败不应影响正常异常处理
        }
    }

    /**
     * 安全获取用户名称。
     * 从当前请求身份读取用户名，避免取值失败掩盖原始异常。
     */
    private String safeGetUserName() {
        try {
            return UserContext.getUserName();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 安全获取租户编号。
     * 记录异常所属租户时允许当前线程没有登录身份。
     */
    private long safeGetTenantId() {
        try {
            return UserContext.getTenantId();
        } catch (Exception e) {
            return 0;
        }
    }
}

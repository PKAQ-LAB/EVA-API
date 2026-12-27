package org.pkaq.eva.web.advice;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.idempotency.IIdempotencyStore;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;


/**
 * 防止重复提交切入点
 *
 * @author PKAQ
 */
@Aspect
@Component
@Slf4j

@ConditionalOnProperty(prefix = "eva", name = "norepeat-check", havingValue = "true")
@RequiredArgsConstructor
public class NoRepeatSubmitAdvice {

    // 重复提交判定存储
    private final IIdempotencyStore idempotencyStore;

    // EVA 应用配置
    private final EvaWebProperties webProperties;

    /**
     * 拦截重复业务提交。
     * 依据请求和防重策略登记提交标识，同一有效期内拒绝重复操作。
     */
    @Around("@annotation(org.pkaq.eva.core.annotation.NoRepeatSubmit)")
    public Object arround(ProceedingJoinPoint pjp) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            HttpServletRequest request = attributes.getRequest();
            // 请求类型
            String method = request.getMethod();
            CurrentUser currentUser = UserContext.currentOrNull();
            long tenantId = currentUser == null ? 0L : currentUser.getTenantId();
            // 同一设备轮换凭据后仍共享防重窗口；请求属性只由认证过滤器绑定。
            var key = tenantId + ":" + method + ":" + request.getAttribute("eva.auth.sessionId")
                    + "-" + request.getServletPath();
            // 沿用历史防重键的字符编码和十六进制摘要，保持现有防重窗口有效
            key = DigestUtils.md5DigestAsHex(key.getBytes());

            // 存储原子占用失败表示同一窗口内已经存在相同请求。
            if (!idempotencyStore.acquire(key, webProperties.getNorepeatTtl())) {
                throw new BizException(CommonCodes.REQUEST_TOO_MORE);
            }
            return pjp.proceed();
        } catch (BizException exception) {
            throw exception;
        } catch (Throwable e) {
            log.error("验证重复提交时出现未知异常!", e);
            throw new BizException(CommonCodes.REQUEST_TOO_MORE);
        }

    }
}

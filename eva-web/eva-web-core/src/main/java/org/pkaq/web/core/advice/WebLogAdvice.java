package org.pkaq.web.core.advice;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

/**
 * 记录控制器执行情况，日志仅使用服务端方法名、执行时长和异常类型。
 *
 * @author PKAQ
 */
@Aspect
@Component
@Slf4j
public class WebLogAdvice {

    /**
     * 匹配 MVC 控制器。
     * 声明请求日志的拦截范围，具体记录由通知执行。
     */
    @Pointcut("@within(org.springframework.web.bind.annotation.RestController) || "
            + "@within(org.springframework.stereotype.Controller)")
    public void webLog() {
    }

    /**
     * 记录耗时，业务载荷和认证凭据只交给调用方。
     * 围绕控制器调用计时并返回原始业务结果。
     */
    @Around("webLog()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.nanoTime();
        Object result = joinPoint.proceed();
        log.debug("控制器 {} 已完成，耗时 {} 毫秒", joinPoint.getSignature().toShortString(),
                (System.nanoTime() - start) / 1_000_000);
        return result;
    }

    /**
     * 异常消息可能包含请求原文，通用访问日志只记录类型。
     * 保留方法与异常类型，供定位失败请求。
     */
    @AfterThrowing(pointcut = "webLog()", throwing = "ex")
    public void doWhenThrowing(JoinPoint joinPoint, Throwable ex) {
        log.error("控制器 {} 抛出 {}", joinPoint.getSignature().toShortString(), ex.getClass().getName());
    }
}

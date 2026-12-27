package org.pkaq.core.mybatis.permission;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

/**
 * 岗位读取窗口只包裹已登记控制器，服务事务仍由原代理管理。
 * @author PKAQ
 * @date 2026-11-01
 */
@Aspect
@Component
@ConditionalOnClass(name = "org.springframework.web.bind.annotation.RestController")
public class PostScopeReadAspect {
    /**
     * 限定指定岗位的读取范围。
     * 仅在执行目标读取方法期间绑定岗位准入所需的身份。
     */
    @Around("@annotation(org.pkaq.core.mybatis.permission.PostScopeRead)"
            + " && @within(org.springframework.web.bind.annotation.RestController)")
    public Object read(ProceedingJoinPoint invocation) throws Throwable {
        try (PostReadScope.Window ignored = PostReadScope.read()) {
            return invocation.proceed();
        }
    }
}

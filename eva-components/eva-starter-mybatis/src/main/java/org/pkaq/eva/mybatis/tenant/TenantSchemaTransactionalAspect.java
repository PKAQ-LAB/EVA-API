package org.pkaq.eva.mybatis.tenant;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.pkaq.eva.access.tenant.TenantContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 在事务业务方法进入时应用可信租户 schema。
 *
 * @author PKAQ
 */
@Aspect
@Component
@Order(TenantRoutingOrder.SCHEMA_ROUTING)
@RequiredArgsConstructor
public class TenantSchemaTransactionalAspect {
    // 租户数据库模式路由器
    private final TenantSchemaRouter router;

    /**
     * 路由。
     * 在业务方法执行期间应用经确认的租户路由。
     */
    @Around("@annotation(tenantSchema)")
    public Object route(ProceedingJoinPoint joinPoint, TenantSchema tenantSchema) throws Throwable {
        Long previousTenantId = TenantContext.tenantId();
        String previousSchemaName = TenantContext.schemaName();
        String previous = router.routeCurrentTransaction();
        try {
            return joinPoint.proceed();
        } finally {
            router.restoreCurrentTransaction(previous);
            restoreTenantContext(previousTenantId, previousSchemaName);
        }
    }

    /**
     * 恢复租户上下文。
     * 恢复进入本次调用前绑定的租户编号和数据库模式。
     */
    private void restoreTenantContext(Long tenantId, String schemaName) {
        // 外层身份或库名不完整时清除本次租户上下文
        if (tenantId == null || schemaName == null) {
            TenantContext.clear();
            return;
        }
        TenantContext.bind(tenantId, schemaName);
    }
}

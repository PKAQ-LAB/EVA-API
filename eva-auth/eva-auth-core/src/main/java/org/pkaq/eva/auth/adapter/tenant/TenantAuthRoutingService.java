package org.pkaq.eva.auth.adapter.tenant;

import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.mybatis.tenant.TenantSchemaRouter;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 在认证事务内按可信租户ID路由私有表。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Component
@RequiredArgsConstructor
public class TenantAuthRoutingService implements ITenantAuthRouter {
    // 编排数据库事务的执行模板
    private final TransactionTemplate transactionTemplate;

    // 租户数据库模式切换服务
    private final TenantSchemaRouter tenantSchemaRouter;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 在租户事务执行认证查询，并恢复调用前的路由和线程上下文。
     * 单体直接调用，按模式隔离时切换事务数据源并恢复上层上下文。
     */
    @Override
    public <T> T execute(Long tenantId, Supplier<T> action) {
        // 无租户隔离时直接执行认证逻辑
        if (!evaConfig.getTenant().isSchemaMode()) {
            return action.get();
        }
        return transactionTemplate.execute(status -> {
            Long previousTenantId = TenantContext.tenantId();
            String previousSchema = TenantContext.schemaName();
            String previousSearchPath = null;
            try {
                previousSearchPath = tenantSchemaRouter.routeCurrentTransaction(tenantId);
                return action.get();
            } finally {
                try {
                    // 完成认证后恢复连接原有的搜索路径
                    if (previousSearchPath != null) {
                        tenantSchemaRouter.restoreCurrentTransaction(previousSearchPath);
                    }
                } finally {
                    // 嵌套查询必须恢复外层身份；路由或恢复失败也不得泄漏线程上下文。
                    if (previousTenantId == null && previousSchema == null) {
                        TenantContext.clear();
                    } else {
                        TenantContext.bind(previousTenantId, previousSchema);
                    }
                }
            }
        });
    }
}

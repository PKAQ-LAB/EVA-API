package org.pkaq.core.mybatis.tenant;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.function.Supplier;

/**
 * 为平台管理员提供服务端可信的目标租户执行边界。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class TargetTenantExecutor {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 租户数据库模式路由器
    private final TenantSchemaRouter router;

    /**
     * 执行目标租户执行器。
     * 为本次操作切换目标租户，回调结束后恢复原先的租户环境。
     */
    public <T> T execute(Long targetTenantId, Supplier<T> callback) {
        // 单体模式无需切换租户上下文
        if (!evaConfig.getTenant().isSchemaMode()) {
            return callback.get();
        }

        // 目标必须是有效的业务租户编号
        if (targetTenantId == null || targetTenantId <= 0L) {
            throw new SecurityException("目标租户非法");
        }

        // 跨租户访问必须由可信的平台身份发起
        if (!evaConfig.isPlatformMode() || ThreadUserHelper.getTenantId() != 0L || !ThreadUserHelper.isAdmin()) {
            throw new SecurityException("只有平台管理员可以指定目标租户");
        }

        // 要求在当前事务内完成目标租户的切换与恢复
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("目标租户执行必须位于事务内");
        }
        Long previousTenantId = TenantContext.tenantId();
        String previousSchemaName = TenantContext.schemaName();
        String previous = router.routeCurrentTransaction(targetTenantId);
        try {
            return callback.get();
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
        // 缺少完整的外层租户绑定时清除上下文
        if (tenantId == null || schemaName == null) {
            TenantContext.clear();
            return;
        }
        TenantContext.bind(tenantId, schemaName);
    }
}

package org.pkaq.eva.mybatis.tenant;

import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 在租户事务中显式访问平台 core 控制面。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class CoreSchemaExecutor {
    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 执行核心库数据库模式执行器。
     * 让回调在核心库的事务上下文中执行。
     */
    public <T> T execute(Function<JdbcTemplate, T> callback) {
        // 未启用独立模式时沿用当前连接执行回调
        if (!evaConfig.getTenant().isSchemaMode()) {
            return callback.apply(jdbcTemplate);
        }

        // 切换核心库路径前必须已有实际事务
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("core schema 访问必须位于租户事务内");
        }
        String previous = jdbcTemplate.queryForObject("SELECT current_setting('search_path')", String.class);
        try {
            jdbcTemplate.queryForObject("SELECT pg_catalog.set_config('search_path', ?, true)",
                    String.class, evaConfig.getTenant().getCoreSchema());
            return callback.apply(jdbcTemplate);
        } finally {
            jdbcTemplate.queryForObject("SELECT pg_catalog.set_config('search_path', ?, true)",
                    String.class, previous);
        }
    }
}

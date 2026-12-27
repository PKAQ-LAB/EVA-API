package org.pkaq.eva.mybatis.tenant;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 使用事务级 search_path 路由租户私有表。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class TenantSchemaRouter {
    // 数据库连接源
    private final DataSource dataSource;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 可信租户模式解析器
    private final TenantSchemaResolver resolver;

    /**
     * 路由当前事务。
     * 只调整当前数据库事务的表查找顺序，避免污染连接池。
     */
    public String routeCurrentTransaction() {
        // 未启用租户模式时不改动数据库的查找路径
        if (!evaConfig.getTenant().isSchemaMode()) {
            return null;
        }
        return routeCurrentTransaction(UserContext.getTenantId());
    }

    /**
     * 根据服务端已验证的租户 ID 设置当前事务路由。
     * 只调整当前数据库事务的表查找顺序，避免污染连接池。
     *
     * @param tenantId 服务端租户 ID
     */
    public String routeCurrentTransaction(Long tenantId) {
        // 单体连接无需建立租户专用路由
        if (!evaConfig.getTenant().isSchemaMode()) {
            return null;
        }

        // 事务级路径必须设置在实际业务事务中
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("租户 schema 路由必须位于事务内");
        }
        String schema = resolver.resolve(tenantId);
        String searchPath = schema + "," + evaConfig.getTenant().getCoreSchema();
        Connection connection = DataSourceUtils.getConnection(dataSource);
        String previous = readSearchPath(connection);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_catalog.set_config('search_path', ?, true)")) {
            statement.setString(1, searchPath);
            statement.execute();
            TenantContext.bind(tenantId, schema);
            return previous;
        } catch (SQLException exception) {
            throw new IllegalStateException("设置租户事务 schema 失败", exception);
        }
    }

    /**
     * 恢复当前事务。
     * 恢复进入本次路由前的事务级表查找顺序。
     */
    public void restoreCurrentTransaction(String searchPath) {
        // 未发生有效路由时无需写回查找路径
        if (!evaConfig.getTenant().isSchemaMode() || searchPath == null) {
            return;
        }
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_catalog.set_config('search_path', ?, true)")) {
            statement.setString(1, searchPath);
            statement.execute();
        } catch (SQLException exception) {
            throw new IllegalStateException("恢复事务 schema 失败", exception);
        }
    }

    /**
     * 读取查找路径。
     * 从当前数据库连接读取生效中的表查找路径。
     */
    private String readSearchPath(Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT current_setting('search_path')");
             var resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getString(1);
        } catch (SQLException exception) {
            throw new IllegalStateException("读取事务 schema 失败", exception);
        }
    }
}

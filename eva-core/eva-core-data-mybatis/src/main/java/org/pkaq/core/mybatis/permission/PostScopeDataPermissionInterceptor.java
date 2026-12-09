package org.pkaq.core.mybatis.permission;

import com.baomidou.mybatisplus.extension.plugins.handler.DataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.sql.SQLException;

/**
 * 沿用原数据权限插件，仅在实际SELECT解析期间登记命令身份。
 * @author PKAQ
 * @date 2026-11-01
 */
public class PostScopeDataPermissionInterceptor extends DataPermissionInterceptor {
    /**
     * 装配岗位读取拦截器。
     * 把数据权限处理器传给查询拦截基类。
     */
    public PostScopeDataPermissionInterceptor(DataPermissionHandler handler) {
        super(handler);
    }

    /**
     * 建立本次查询的岗位读取窗口。
     * 在实际查询执行前建立岗位权限所需的语句上下文。
     */
    @Override
    public void beforeQuery(Executor executor, MappedStatement statement, Object parameter,
                            RowBounds bounds, ResultHandler resultHandler, BoundSql sql) throws SQLException {
        // 仅对符合条件的查询开放岗位读取窗口
        if (statement.getSqlCommandType() != SqlCommandType.SELECT) {
            super.beforeQuery(executor, statement, parameter, bounds, resultHandler, sql);
            return;
        }
        try (PostReadScope.Window ignored = PostReadScope.select(statement.getId())) {
            super.beforeQuery(executor, statement, parameter, bounds, resultHandler, sql);
        }
    }
}

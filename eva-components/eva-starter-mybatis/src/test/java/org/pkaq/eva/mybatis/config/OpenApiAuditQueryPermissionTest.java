package org.pkaq.eva.mybatis.config;

import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import java.util.List;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.log.OpenApiAuditQueryScope;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 集中审计读取窗口仅豁免指定Mapper，不能传播到其他表或身份。
 * @author PKAQ
 * @date 2026-10-24
 */
class OpenApiAuditQueryPermissionTest {
    private static final String MAPPER = "org.pkaq.eva.auth.adapter.audit.mapper.OpenApiCallLogMapper.";
    private final EvaConfig config = new EvaConfig();
    private final DataPermissionInterceptor interceptor =
            new DataPermissionInterceptor(new MybatisPlusDataPermissionHandler(config));

    @Test
    void detailListAndPaginationCountRequireWindowEvenWithEmptyScopes() {
        for (String method : List.of("selectById", "selectList", "selectCount", "selectList_mpCount",
                "selectPage_mpCount")) {
            assertThrows(RuntimeException.class, () -> intercept(MAPPER + method, "API_CALL_LOG"));
            UserContext.runWith(user(), () -> {
                assertThrows(RuntimeException.class, () -> intercept(MAPPER + method, "API_CALL_LOG"));
                OpenApiAuditQueryScope.read(() -> {
                    String sql = intercept(MAPPER + method, "API_CALL_LOG");
                    assertFalse(sql.contains("CREATE_ID"));
                    assertFalse(sql.contains("1 = 0"));
                    return null;
                });
                assertThrows(RuntimeException.class, () -> intercept(MAPPER + method, "API_CALL_LOG"));
            });
        }
    }

    @Test
    void unrelatedMapperAndOtherTablesCannotUseAuditExemption() {
        config.getDataPermission().setEnable(true);
        UserContext.runWith(user(), () -> OpenApiAuditQueryScope.read(() -> {
            assertThrows(RuntimeException.class, () -> intercept("other.Mapper.selectList", "API_CALL_LOG"));
            assertThrows(RuntimeException.class, () -> intercept(MAPPER + "customRead", "API_CALL_LOG"));
            assertTrue(intercept(MAPPER + "selectList", "SYS_MODULE").contains("1 = 0"));
            assertTrue(intercept("other.Mapper.selectList", "SYS_MODULE").contains("1 = 0"));
            return null;
        }));
    }

    @Test
    void scopeDoesNotSurviveUserSwitchOrExceptionalExit() {
        UserContext.runWith(user(), () -> {
            assertThrows(IllegalStateException.class, () -> OpenApiAuditQueryScope.read(() -> {
                UserContext.runWith(user(), () -> assertThrows(RuntimeException.class,
                        () -> intercept(MAPPER + "selectById", "API_CALL_LOG")));
                OpenApiAuditQueryScope.read(() -> intercept(MAPPER + "selectById", "API_CALL_LOG"));
                intercept(MAPPER + "selectById", "API_CALL_LOG");
                throw new IllegalStateException("模拟读取失败");
            }));
            assertThrows(RuntimeException.class, () -> intercept(MAPPER + "selectById", "API_CALL_LOG"));
        });
    }

    @Test
    void anonymousAndPositiveTenantCannotOpenWindow() {
        assertThrows(RuntimeException.class, () -> OpenApiAuditQueryScope.read(() -> null));
        UserContext.runWith(user().setTenantId(12L), () ->
                assertThrows(RuntimeException.class, () -> OpenApiAuditQueryScope.read(() -> null)));
    }

    private String intercept(String statementId, String table) {
        Configuration configuration = new Configuration();
        MappedStatement statement = new MappedStatement.Builder(configuration, statementId,
                new StaticSqlSource(configuration, "SELECT * FROM " + table), SqlCommandType.SELECT).build();
        BoundSql sql = statement.getBoundSql(null);
        try {
            interceptor.beforeQuery(null, statement, null, RowBounds.DEFAULT, null, sql);
        } catch (java.sql.SQLException exception) {
            throw new AssertionError(exception);
        }
        return sql.getSql();
    }

    private CurrentUser user() {
        return new CurrentUser().setUserId(7L).setTenantId(0L).setDataScopes(List.of());
    }
}

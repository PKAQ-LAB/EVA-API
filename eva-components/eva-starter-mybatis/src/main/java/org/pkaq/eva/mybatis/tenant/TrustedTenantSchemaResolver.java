package org.pkaq.eva.mybatis.tenant;

import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 仅从平台控制面租户记录解析 schema，禁止客户端提供 schema 名。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class TrustedTenantSchemaResolver implements TenantSchemaResolver {
    private static final Pattern SAFE_SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 解析可信租户 Schema解析器。
     * 通过可信租户配置取得实际使用的数据库模式名。
     */
    @Override
    public String resolve(Long tenantId) {
        // 单体模式直接使用配置的共享库模式名
        if (!evaConfig.getTenant().isSchemaMode()) {
            return evaConfig.getTenant().getStandaloneSchema();
        }

        // 解析私有库前必须具备可信租户编号
        if (tenantId == null || tenantId <= 0L) {
            throw new IllegalStateException("缺少可信租户上下文");
        }
        String schema = jdbcTemplate.queryForObject("""
                SELECT SCHEMA_NAME FROM SYS_TENANT
                WHERE ID = ? AND COALESCE(DELETED, 0) = 0 AND COALESCE(FROZEN, 0) <> 1
                """, String.class, tenantId);
        validate(schema);
        return schema;
    }

    /**
     * 校验租户数据库模式名。
     * 对照安全标识符规则检查传入的模式名。
     */
    public void validate(String schema) {
        String prefix = evaConfig.getTenant().getPrefix();

        // 只接受符合标识符白名单的数据库模式名
        if (schema == null || !SAFE_SCHEMA.matcher(schema).matches()
                || prefix == null || !schema.startsWith(prefix)) {
            throw new IllegalStateException("租户 schema 配置非法");
        }
    }

}

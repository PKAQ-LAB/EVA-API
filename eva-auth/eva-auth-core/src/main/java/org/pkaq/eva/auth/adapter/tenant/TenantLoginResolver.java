package org.pkaq.eva.auth.adapter.tenant;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.spi.ITenantIdentityResolver;
import org.pkaq.eva.auth.tenant.TenantLoginIdentity;
import org.pkaq.eva.mybatis.tenant.TenantSchemaResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 从 core 控制面解析租户，禁止接收客户端 schema 名。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class TenantLoginResolver implements ITenantIdentityResolver {
    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 可信租户与数据库模式映射解析器
    private final TenantSchemaResolver tenantSchemaResolver;

    /**
     * 按租户编码确定登录范围。
     * 解析有效租户标识和模式代次，单体使用固定身份。
     */
    public TenantLoginIdentity resolveCode(String tenantCode) {
        // 单体登录直接使用默认身份范围
        if (!evaConfig.getTenant().isSchemaMode()) {
            return new TenantLoginIdentity(0L, 0L);
        }

        // 租户登录必须提供可解析的租户编码
        if (tenantCode == null || tenantCode.isBlank()) {
            throw new IllegalArgumentException("schema模式登录必须提供tenantCode");
        }
        Long tenantId = jdbcTemplate.queryForObject("""
                SELECT ID FROM SYS_TENANT
                WHERE CODE = ? AND COALESCE(DELETED, 0) = 0
                  AND COALESCE(FROZEN, 0) <> 1
                  AND (EXPIRATION_DATE IS NULL OR EXPIRATION_DATE > CURRENT_TIMESTAMP)
                """, Long.class, tenantCode.trim());
        return resolveId(tenantId);
    }

    /**
     * 校验凭据中的租户归属。
     * 根据租户编号获取当前映射，供后续校验模式是否仍然一致。
     */
    public TenantLoginIdentity resolveId(Long tenantId) {
        // 单体登录直接使用默认身份范围
        if (!evaConfig.getTenant().isSchemaMode()) {
            return new TenantLoginIdentity(0L, 0L);
        }

        // 仅允许按有效业务租户编号恢复身份
        if (tenantId == null || tenantId <= 0L) {
            throw new IllegalArgumentException("缺少可信租户ID");
        }
        Integer available = jdbcTemplate.queryForObject("""
                SELECT COUNT(1) FROM SYS_TENANT
                WHERE ID = ? AND COALESCE(DELETED, 0) = 0
                  AND COALESCE(FROZEN, 0) <> 1
                  AND (EXPIRATION_DATE IS NULL OR EXPIRATION_DATE > CURRENT_TIMESTAMP)
                """, Integer.class, tenantId);

        // 租户不存在或未启用时拒绝登录
        if (available == null || available != 1) {
            throw new IllegalStateException("租户不可用");
        }
        String schema = tenantSchemaResolver.resolve(tenantId);
        return new TenantLoginIdentity(tenantId, generation(schema));
    }

    /**
     * 生成数据库模式代次。
     * 对模式名称计算摘要，用于识别旧凭据所指向的映射。
     */
    private long generation(String schema) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(schema.getBytes(StandardCharsets.UTF_8));
            return Long.parseUnsignedLong(HexFormat.of().formatHex(digest, 0, 8), 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("无法计算租户schema代次", exception);
        }
    }
}

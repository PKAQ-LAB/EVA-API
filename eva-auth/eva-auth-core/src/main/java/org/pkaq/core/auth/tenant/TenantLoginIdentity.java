package org.pkaq.core.auth.tenant;

/**
 * 服务端解析的可信租户登录身份。
 *
 * @author PKAQ
 */
public record TenantLoginIdentity(
        // 数据所属租户 ID
        Long tenantId,
        // 租户数据库模式的版本号
        long schemaGeneration) {
}

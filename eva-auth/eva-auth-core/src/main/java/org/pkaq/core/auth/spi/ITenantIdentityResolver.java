package org.pkaq.core.auth.spi;

import org.pkaq.core.auth.tenant.TenantLoginIdentity;

/**
 * 可信租户身份解析契约。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface ITenantIdentityResolver {
    /**
     * 通过租户编码解析登录身份。
     * 解析有效租户标识和模式代次，单体使用固定身份。
     */
    TenantLoginIdentity resolveCode(String tenantCode);
    /**
     * 通过可信租户标识解析登录身份。
     * 根据租户编号获取当前映射，供后续校验模式是否仍然一致。
     */
    TenantLoginIdentity resolveId(Long tenantId);
}

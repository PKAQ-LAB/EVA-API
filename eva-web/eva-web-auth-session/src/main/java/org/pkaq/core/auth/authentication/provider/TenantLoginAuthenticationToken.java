package org.pkaq.core.auth.authentication.provider;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;

/**
 * 携带服务端已解析租户身份的登录认证令牌。
 *
 * @author PKAQ
 */
public class TenantLoginAuthenticationToken extends UsernamePasswordAuthenticationToken {
    // 数据所属租户 ID
    private final Long tenantId;

    /**
     * 封装租户登录请求。
     * 将已解析的租户编号与本次账号凭据一并传给认证提供者。
     */
    public TenantLoginAuthenticationToken(Object principal, Object credentials, Long tenantId,
                                          Collection<? extends GrantedAuthority> authorities) {
        super(principal, credentials, authorities);
        this.tenantId = tenantId;
    }

    /**
     * 获取本次认证的租户编号。
     * 为账号查询提供已确定的租户范围。
     */
    public Long getTenantId() {
        return tenantId;
    }
}

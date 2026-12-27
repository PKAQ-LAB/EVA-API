package org.pkaq.eva.auth.properties;

import lombok.Data;

/**
 * 约定浏览器认证 Cookie 的作用范围和安全属性。
 * @author PKAQ
 */
@Data
public class Cookie {
    // 是否仅允许 HTTPS 传输
    private boolean secure;

    // Cookie 跨站策略
    private String sameSite = "Lax";
}

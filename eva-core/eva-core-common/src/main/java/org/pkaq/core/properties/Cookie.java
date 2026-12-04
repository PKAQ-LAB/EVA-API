package org.pkaq.core.properties;

import lombok.Data;

/**
 * @author PKAQ
 */
@Data
public class Cookie {
    /**
     * 是否仅允许 HTTPS 传输。
     */
    private boolean secure;

    /**
     * Cookie 跨站策略。
     */
    private String sameSite = "Lax";
}

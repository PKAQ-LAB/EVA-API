package org.pkaq.core.auth.session;

import java.util.UUID;
import java.util.regex.Pattern;

/** Spring Session 身份凭据；公开审计编号另存为会话属性。 */
public final class SessionKey {
    private static final Pattern FORMAT = Pattern.compile("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}");
    private final String value;

    private SessionKey(String value) {
        this.value = value;
    }

    public static SessionKey create() {
        return new SessionKey(UUID.randomUUID().toString());
    }

    public static SessionKey parse(String value) {
        return value != null && value.length() == 36 && FORMAT.matcher(value).matches() ? new SessionKey(value) : null;
    }

    /** 仅在交付凭据及访问会话仓库时使用。 */
    public String wireValue() {
        return value;
    }
}

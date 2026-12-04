package org.pkaq.core.auth.session;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.web.core.utils.CookieUtils;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 浏览器与原生应用共享服务端会话，传输方式在签发时绑定，业务代码不接触原始秘密。
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class SessionTransport {
    public static final String COOKIE = "eva_session";
    public static final String WEB = "web";
    public static final String NATIVE = "native";
    public static final String RECORD = "eva.auth.session";
    public static final String SESSION_ID = "eva.auth.sessionId";
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");
    private final EvaConfig config;

    /** 根据实际传输渠道取凭据，混合渠道和重复头均明确拒绝。 */
    public Input read(HttpServletRequest request) {
        List<String> authorization = Collections.list(request.getHeaders("Authorization"));
        String cookie = null;
        if (request.getCookies() != null) {
            for (Cookie candidate : request.getCookies()) {
                if (COOKIE.equals(candidate.getName())) {
                    if (cookie != null) {
                        throw new IllegalArgumentException("重复会话 Cookie");
                    }
                    cookie = candidate.getValue();
                }
            }
        }
        if (authorization.size() > 1 || cookie != null && !authorization.isEmpty()) {
            throw new IllegalArgumentException("会话传输方式冲突");
        }
        if (authorization.isEmpty()) {
            return new Input(WEB, SessionKey.parse(cookie), cookie != null);
        }
        String header = authorization.getFirst();
        return new Input(NATIVE, header.startsWith("Bearer ") ? SessionKey.parse(header.substring(7)) : null, true);
    }

    /** 浏览器写请求需提交不可由跨站表单设置的标头，并拒绝未受信任的来源。 */
    public boolean trustedWrite(HttpServletRequest request) {
        if (SAFE.contains(request.getMethod())) {
            return true;
        }
        if (!"1".equals(request.getHeader("X-EVA-Request"))) {
            return false;
        }
        String origin = request.getHeader("Origin");
        if (origin == null) {
            return !"cross-site".equals(request.getHeader("Sec-Fetch-Site"));
        }
        if (config.getAuth().getSession().getTrustedOrigins().contains(origin)) {
            return true;
        }
        var uri = URI.create(request.getRequestURL().toString());
        return (uri.getScheme() + "://" + uri.getRawAuthority()).equalsIgnoreCase(origin);
    }

    /** 原生登录入口不向浏览器脚本签发可读凭据。 */
    public boolean nativeRequest(HttpServletRequest request) {
        return request.getHeader("Origin") == null && request.getHeader("Sec-Fetch-Mode") == null
                && request.getHeader("Sec-Fetch-Site") == null;
    }

    /** Cookie 可保留到绝对到期时间，空闲过期由服务端判断，避免活跃浏览器提前失去凭据。 */
    public void issue(HttpServletResponse response, SessionDecision decision) {
        var cookie = config.getCookie();
        int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(0L,
                (decision.session().absolute() - System.currentTimeMillis() + 999L) / 1000L));
        CookieUtils.addCookie(response, COOKIE, decision.issued().wireValue(), seconds, "/", null,
                cookie.isSecure(), cookie.getSameSite());
    }

    /** 撤销成功才删除本设备 Cookie，并保持 host-only 范围。 */
    public void clear(HttpServletResponse response) {
        var cookie = config.getCookie();
        CookieUtils.clearCookie(response, COOKIE, "/", null, cookie.isSecure(), cookie.getSameSite());
    }

    /** 不将秘密作为字符串字段暴露在默认日志表示中。 */
    public record Input(String channel, SessionKey key, boolean supplied) { }
}

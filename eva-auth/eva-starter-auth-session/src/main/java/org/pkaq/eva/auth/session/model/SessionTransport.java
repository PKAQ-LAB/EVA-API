package org.pkaq.eva.auth.session.model;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.web.util.CookieUtils;
import org.springframework.stereotype.Component;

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

    // EVA 应用配置
    private final AuthConfig config;

    /**
     * 根据实际传输渠道取凭据，混合渠道和重复头均明确拒绝。
     * 检查认证头和 Cookie 的来源，拒绝混用或重复凭据。
     */
    public Input read(HttpServletRequest request) {
        List<String> authorization = Collections.list(request.getHeaders("Authorization"));
        String cookie = null;

        // 浏览器携带凭据时检查其中的会话标识
        if (request.getCookies() != null) {
            // 遍历请求凭据以识别会话及重复项
            for (Cookie candidate : request.getCookies()) {
                // 仅从约定名称的凭据读取网页会话
                if (COOKIE.equals(candidate.getName())) {
                    // 拒绝同一请求携带多个网页会话
                    if (cookie != null) {
                        throw new IllegalArgumentException("重复会话 Cookie");
                    }
                    cookie = candidate.getValue();
                }
            }
        }

        // 拒绝重复授权头或网页与原生凭据混用
        if (authorization.size() > 1 || cookie != null && !authorization.isEmpty()) {
            throw new IllegalArgumentException("会话传输方式冲突");
        }

        // 没有授权头时按网页通道读取会话
        if (authorization.isEmpty()) {
            return new Input(WEB, SessionKey.parse(cookie), cookie != null);
        }
        String header = authorization.getFirst();
        return new Input(NATIVE, header.startsWith("Bearer ") ? SessionKey.parse(header.substring(7)) : null, true);
    }

    /**
     * 浏览器写请求需提交不可由跨站表单设置的标头，并拒绝未受信任的来源。
     * 区分安全方法并检查自定义防跨站请求头。
     */
    public boolean trustedWrite(HttpServletRequest request) {
        // 安全读请求无需网页写入校验
        if (SAFE.contains(request.getMethod())) {
            return true;
        }

        // 网页写入必须带有约定的请求标记
        if (!"1".equals(request.getHeader("X-EVA-Request"))) {
            return false;
        }
        String origin = request.getHeader("Origin");

        // 缺少来源头时仍拒绝浏览器标明的跨站请求
        if (origin == null) {
            return !"cross-site".equals(request.getHeader("Sec-Fetch-Site"));
        }

        // 明确受信的来源允许提交网页写请求
        if (config.getAuth().getSession().getTrustedOrigins().contains(origin)) {
            return true;
        }
        var uri = URI.create(request.getRequestURL().toString());
        return (uri.getScheme() + "://" + uri.getRawAuthority()).equalsIgnoreCase(origin);
    }

    /**
     * 原生登录入口不向浏览器脚本签发可读凭据。
     * 利用浏览器特有来源和请求头排除网页调用。
     */
    public boolean nativeRequest(HttpServletRequest request) {
        return request.getHeader("Origin") == null && request.getHeader("Sec-Fetch-Mode") == null
                && request.getHeader("Sec-Fetch-Site") == null;
    }

    /**
     * Cookie 可保留到绝对到期时间，空闲过期由服务端判断，避免活跃浏览器提前失去凭据。
     * 依据会话剩余期限和安全策略设置有效期。
     */
    public void issue(HttpServletResponse response, SessionDecision decision) {
        var cookie = config.getCookie();
        int seconds = (int) Math.min(Integer.MAX_VALUE, Math.max(0L,
                (decision.session().absolute() - System.currentTimeMillis() + 999L) / 1000L));
        CookieUtils.addCookie(response, COOKIE, decision.issued().wireValue(), seconds, "/", null,
                cookie.isSecure(), cookie.getSameSite());
    }

    /**
     * 撤销成功才删除本设备 Cookie，并保持 host-only 范围。
     * 沿用签发路径及安全参数并将有效期置零。
     */
    public void clear(HttpServletResponse response) {
        var cookie = config.getCookie();
        CookieUtils.clearCookie(response, COOKIE, "/", null, cookie.isSecure(), cookie.getSameSite());
    }

    /**
     * 不将秘密作为字符串字段暴露在默认日志表示中。
     */
    public record Input(
            // 发起认证的客户端通道
            String channel,
            // 请求携带的会话密钥
            SessionKey key,
            // 请求是否携带会话凭据
            boolean supplied) { }
}

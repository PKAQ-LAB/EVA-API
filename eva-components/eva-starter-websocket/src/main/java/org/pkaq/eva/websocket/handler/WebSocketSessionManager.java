package org.pkaq.eva.websocket.handler;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.WebSocketSession;

/**
 * 按连接标识登记、查找及清理在线会话。
 * Websocket Session Manager
 *
 * @author
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class WebSocketSessionManager {
    private static final String RECIPIENT = WebSocketSessionManager.class.getName() + ".recipient";

    /**
     * 记录一次握手绑定的租户与用户编号。
     */
    private record Recipient(long tenantId, long userId) {
    }

    /**
     * 保存握手时确认的接收人。
     * 连接属性只存储不可变的编号快照。
     */
    static void bindRecipient(Map<String, Object> attributes, long tenantId, long userId) {
        attributes.put(RECIPIENT, new Recipient(tenantId, userId));
    }

    /**
     * 判断连接是否属于目标用户。
     * 租户和用户需同时匹配，缺少握手身份时拒绝投递。
     */
    public static boolean belongsTo(WebSocketSession session, long tenantId, long userId) {
        return session.getAttributes().get(RECIPIENT) instanceof Recipient recipient
                && recipient.tenantId() == tenantId && recipient.userId() == userId;
    }

    /**
     * 保存连接 session 的地方
     */
    protected static final ConcurrentMap<String, WebSocketSession> SESSION_POOL = new ConcurrentHashMap<>();

    /**
     * 添加 session
     * 以会话键保存连接，供后续定向发送时查找。
     *
     * @param key
     */
    public static void add(String key, WebSocketSession session) {
        // 添加 session
        SESSION_POOL.put(key, session);
    }

    /**
     * 删除 session,会返回删除的 session
     * 将 SESSION_POOL.remove 的结果作为本次调用的返回值。
     *
     * @param key
     * @return
     */
    public static WebSocketSession remove(String key) {
        // 删除 session
        return SESSION_POOL.remove(key);
    }

    /**
     * 删除并同步关闭连接
     * 先从会话池移除登记，再关闭仍存在的连接。
     *
     * @param key
     */
    public static void removeAndClose(String key) {
        WebSocketSession session = remove(key);

        // 只关闭已登记的连接
        if (session != null) {
            try {
                // 关闭连接
                session.close();
            } catch (IOException e) {
                log.warn("关闭连接失败，连接编号 {}", key, e);
            }
        }
    }

    /**
     * 获得 session
     * 按会话键从当前连接池读取对应的 WebSocket 会话。
     *
     * @param key
     * @return
     */
    public static WebSocketSession get(String key) {
        // 获得 session
        return SESSION_POOL.get(key);
    }

    /**
     * 列出网页连接会话管理器。
     * 将 SESSION_POOL.values 的结果作为本次调用的返回值。
     */
    public static Collection<WebSocketSession> list() {
        // 获得 session
        return SESSION_POOL.values();
    }
}
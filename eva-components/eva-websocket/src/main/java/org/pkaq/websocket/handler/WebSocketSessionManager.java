package org.pkaq.websocket.handler;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 按连接标识登记、查找及清理在线会话。
 * Websocket Session Manager
 *
 * @author
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class WebSocketSessionManager {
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
                SESSION_POOL.remove(key);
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
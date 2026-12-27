package org.pkaq.eva.websocket.service;

import java.io.IOException;
import java.util.HashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.websocket.handler.UserHandshakeInterceptor;
import org.pkaq.eva.websocket.handler.WebSocketHandler;
import org.pkaq.eva.websocket.handler.WebSocketSessionManager;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证连接标识与服务端身份在消息发送时相互独立。
 */
class WebSocketServiceTest {
    private final WebSocketService service = new WebSocketService();
    private final WebSocketHandler handler = new WebSocketHandler();

    /**
     * 清除本用例的模拟连接。
     * 避免共享连接池使下一用例产生额外投递。
     */
    @AfterEach
    void clearSessions() {
        WebSocketSessionManager.list().clear();
    }

    /**
     * 验证多端与租户隔离。
     * 同号跨租户、其他用户、匿名以及未绑定用户的连接不得收到消息。
     */
    @Test
    void sendsOnlyToVerifiedUser() throws Exception {
        WebSocketSession first = connect("first", 12, 7);
        WebSocketSession second = connect("second", 12, 7);
        WebSocketSession otherTenant = connect("third", 13, 7);
        WebSocketSession otherUser = connect("fourth", 12, 8);
        WebSocketSession anonymous = connect("7", 12, 0);
        service.sendToUser(12, 7, "通知");
        verify(first).sendMessage(new TextMessage("通知"));
        verify(second).sendMessage(new TextMessage("通知"));
        verify(otherTenant, never()).sendMessage(any());
        verify(otherUser, never()).sendMessage(any());
        verify(anonymous, never()).sendMessage(any());
        service.sendMsg(new String[]{"7"}, "按连接");
        verify(anonymous).sendMessage(new TextMessage("按连接"));
    }

    /**
     * 核对认证身份与路由冲突的拒绝行为。
     * 不能绑定到任一租户的用户推送范围。
     */
    @Test
    void rejectsConflictingTenant() throws Exception {
        TenantContext.bind(15L, "tenant15");
        try {
            WebSocketSession conflict = connect("conflict", 12, 7);
            service.sendToUser(12, 7, "通知");
            service.sendToUser(15, 7, "通知");
            verify(conflict, never()).sendMessage(any());
        } finally {
            TenantContext.clear();
        }
    }

    /**
     * 验证平台租户与单端断开。
     * 失效连接和发送异常不影响同一用户的其余连接。
     */
    @Test
    void isolatesClosedAndFailedSessions() throws Exception {
        WebSocketSession closed = connect("closed", 0, 3);
        handler.afterConnectionClosed(closed, CloseStatus.NORMAL);
        WebSocketSession broken = connect("broken", 0, 3);
        doThrow(new IOException("连接中断")).when(broken).sendMessage(any());
        WebSocketSession open = connect("open", 0, 3);
        service.sendToUser(0, 3, "更新");
        service.broadcastMsg("心跳");
        verify(open).sendMessage(new TextMessage("更新"));
        verify(open).sendMessage(new TextMessage("心跳"));
        verify(closed, never()).sendMessage(any());
    }

    /**
     * 模拟已认证或匿名握手。
     * 同时放入客户端同名参数，验证只使用服务端上下文。
     */
    private WebSocketSession connect(String id, long tenantId, long userId) {
        WebSocketSession session = mock(WebSocketSession.class);
        var attributes = new HashMap<String, Object>();
        attributes.put("userId", 7L);
        attributes.put("tenantId", 12L);
        var interceptor = new UserHandshakeInterceptor();

        // 匿名握手没有可用的执行人。
        if (userId == 0L) {
            interceptor.beforeHandshake(null, null, handler, attributes);
        } else {
            CurrentUser actor = new CurrentUser().setTenantId(tenantId).setUserId(userId);
            UserContext.runWith(actor, () -> interceptor.beforeHandshake(null, null, handler, attributes));
        }
        when(session.getAttributes()).thenReturn(attributes);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        handler.afterConnectionEstablished(session);
        return session;
    }
}

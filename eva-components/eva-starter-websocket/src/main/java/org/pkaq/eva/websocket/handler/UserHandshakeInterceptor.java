package org.pkaq.eva.websocket.handler;

import java.util.Map;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.tenant.TenantContext;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * 在连接升级时记录已认证的接收人。
 * 只保留服务端绑定的身份编号，不读取客户端传入的身份参数。
 */
public final class UserHandshakeInterceptor implements HandshakeInterceptor {
    /**
     * 绑定连接接收人。
     * 未认证连接仍可使用连接编号，不参与用户定向发送。
     */
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Map<String, Object> attributes) {
        CurrentUser user = UserContext.currentOrNull();

        // 缺失身份或认证与路由的租户不一致时，连接不得参加用户推送。
        Long bound = TenantContext.tenantId();

        // 平台与单体可使用租户零，租户应用必须绑定有效的租户编号。
        if (user == null || user.getUserId() <= 0 || user.getTenantId() < 0
                || (AccessConstants.MODE_SAAS.equalsIgnoreCase(user.getApplicationMode()) && user.getTenantId() == 0)
                || (bound != null && bound != user.getTenantId())
                || (bound == null && TenantContext.schemaName() != null)) {
            return true;
        }
        WebSocketSessionManager.bindRecipient(attributes, user.getTenantId(), user.getUserId());
        return true;
    }

    /**
     * 完成握手。
     * 接收人随连接属性释放，无需维护额外索引。
     */
    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler handler, Exception exception) {
    }
}

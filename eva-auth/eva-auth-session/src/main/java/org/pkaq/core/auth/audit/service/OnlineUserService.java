package org.pkaq.core.auth.audit.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.audit.vo.OnlineUserVo;
import org.pkaq.core.auth.spi.IAuthSessionStore;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 在线用户查询与下线服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class OnlineUserService {
    private final IAuthSessionStore sessions;
    private final EvaConfig evaConfig;
    private final org.pkaq.core.auth.spi.ILoginAudit loginLogService;

    /**
     * 查询当前可管理租户范围内的在线用户。
     *
     * @param userId 可选用户ID
     * @param targetTenantId 平台管理员可选目标租户ID
     * @return 在线用户列表
     */
    public List<OnlineUserVo> list(Long userId, Long targetTenantId) {
        Long tenantId = resolveTenantId(targetTenantId);
        return sessions.list(tenantId).stream()
                .filter(record -> tenantId == null || tenantId == record.tenantId())
                .filter(record -> userId == null || userId == record.userId())
                .map(this::toVo)
                .toList();
    }

    /**
     * 将指定用户强制下线。
     *
     * @param userId 用户ID
     * @param targetTenantId 平台管理员可选目标租户ID
     */
    public void offline(Long userId, Long targetTenantId) {
        if (userId == null) {
            throw new IllegalArgumentException("用户ID不能为空");
        }
        Long tenantId = resolveTenantId(targetTenantId);
        if (tenantId == null) {
            throw new IllegalArgumentException("平台模式下必须指定目标租户ID");
        }
        sessions.removeUser(tenantId, userId);
        loginLogService.closeUserSessions(tenantId, userId, "ADMIN_FORCED");
    }

    private Long resolveTenantId(Long targetTenantId) {
        if (evaConfig.isStandaloneMode()) {
            return 0L;
        }
        ThreadUser currentUser = ThreadUserHelper.getCurrentUserOrNull();
        if (currentUser == null) {
            throw new SecurityException("未登录用户不能管理在线会话");
        }
        if (evaConfig.isPlatformMode() && ThreadUserHelper.isAdmin()) {
            if (targetTenantId != null && targetTenantId < 0L) {
                throw new IllegalArgumentException("目标租户ID不能为负数");
            }
            return targetTenantId;
        }
        return currentUser.getTenantId();
    }

    private OnlineUserVo toVo(SessionRecord session) {
        var client = session.profile().device();
        var vo = new OnlineUserVo();
        vo.setTenantId(session.tenantId());
        vo.setUserId(session.userId());
        vo.setSessionId(session.id());
        vo.setAccount(session.profile().user().getAccount());
        vo.setDevice(client.deviceType());
        vo.setVersion(client.clientVersion());
        vo.setIp(client.ip());
        vo.setDeviceModel(client.deviceModel());
        vo.setOsName(client.osName());
        vo.setOsVersion(client.osVersion());
        vo.setBrowserName(client.browserName());
        vo.setBrowserVersion(client.browserVersion());
        vo.setIssuedAt(session.rotated());
        vo.setExpireAt(session.expires());
        vo.setLoginTime(session.created());
        vo.setLastActiveAt(session.lastAccessed());
        return vo;
    }
}

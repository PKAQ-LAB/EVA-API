package org.pkaq.eva.auth.session.audit.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.audit.vo.OnlineUserVo;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.auth.session.spi.IAuthSessionStore;
import org.pkaq.eva.auth.session.spi.ILoginAudit;
import org.springframework.stereotype.Service;

/**
 * 在线用户查询与下线服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class OnlineUserService {
    // 设备会话存储服务
    private final IAuthSessionStore sessions;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 登录审计日志服务
    private final ILoginAudit loginLogService;

    /**
     * 查询当前可管理租户范围内的在线用户。
     * 在允许访问的租户内列出有效登录及终端资料。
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
     * 校验目标租户和用户标识，使该账号的设备会话失效。
     *
     * @param userId 用户ID
     * @param targetTenantId 平台管理员可选目标租户ID
     */
    public void offline(Long userId, Long targetTenantId) {
        // 强制下线必须明确目标用户
        if (userId == null) {
            throw new IllegalArgumentException("用户ID不能为空");
        }
        Long tenantId = resolveTenantId(targetTenantId);

        // 强制下线不能缺少租户范围
        if (tenantId == null) {
            throw new IllegalArgumentException("平台模式下必须指定目标租户ID");
        }
        sessions.removeUser(tenantId, userId);
        loginLogService.closeUserSessions(tenantId, userId, "ADMIN_FORCED");
    }

    /**
     * 确定在线用户管理范围。
     * 单体固定使用零号空间，租户模式按操作人资格限制目标。
     */
    private Long resolveTenantId(Long targetTenantId) {
        // 单体在线会话统一归入零租户
        if (evaConfig.isStandaloneMode()) {
            return 0L;
        }
        CurrentUser currentUser = UserContext.currentOrNull();

        // 没有登录身份时禁止解析下线范围
        if (currentUser == null) {
            throw new SecurityException("未登录用户不能管理在线会话");
        }

        // 平台管理员可指定需要管理的租户
        if (evaConfig.isPlatformMode() && UserContext.isPlatformAdmin()) {
            // 拒绝负数租户编号，避免扩大下线范围
            if (targetTenantId != null && targetTenantId < 0L) {
                throw new IllegalArgumentException("目标租户ID不能为负数");
            }
            return targetTenantId;
        }
        return currentUser.getTenantId();
    }

    /**
     * 整理在线设备视图。
     * 提取账号、终端及会话时间，不向页面返回可用凭据。
     */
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

package org.pkaq.eva.auth.jwt.audit.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.audit.vo.OnlineUserVo;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.springframework.stereotype.Service;

/**
 * 在线用户查询与下线服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class OnlineUserService {
    // 设备令牌缓存与撤销工具
    private final CacheTokenUtil tokenUtil;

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
        Map<?, ?> tokens = tokenUtil.getTokens(tenantId);

        // 没有可用会话时返回空在线名单
        if (tokens == null || tokens.isEmpty()) {
            return Collections.emptyList();
        }
        return tokens.entrySet().stream()
                .filter(entry -> tenantId == null || String.valueOf(entry.getKey()).startsWith(tenantId + ":"))
                .map(entry -> toVo(entry.getKey(), entry.getValue()))
                .filter(vo -> vo != null && (userId == null || userId.equals(vo.getUserId())))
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
        loginLogService.closeUserSessions(tenantId, userId, "ADMIN_FORCED");
        tokenUtil.removeToken(tenantId, userId);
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
    private OnlineUserVo toVo(Object cacheKey, Object value) {
        // 跳过无法解析为在线会话的缓存值
        if (!(value instanceof Map<?, ?> token)) {
            return null;
        }
        String[] keyParts = String.valueOf(cacheKey).split(":", 3);

        // 忽略不符合会话键结构的历史数据
        if (keyParts.length != 3) {
            return null;
        }
        try {
            OnlineUserVo vo = new OnlineUserVo();
            vo.setTenantId(Long.valueOf(keyParts[0]));
            vo.setUserId(Long.valueOf(keyParts[1]));
            vo.setAccount(stringValue(token.get("loginAccount")));
            vo.setSessionId(keyParts[2]);
            vo.setDevice(stringValue(token.get("device")));
            vo.setVersion(stringValue(token.get("version")));
            vo.setIp(stringValue(token.get("ip")));
            vo.setDeviceModel(stringValue(token.get("deviceModel")));
            vo.setOsName(stringValue(token.get("osName")));
            vo.setOsVersion(stringValue(token.get("osVersion")));
            vo.setBrowserName(stringValue(token.get("browserName")));
            vo.setBrowserVersion(stringValue(token.get("browserVersion")));
            vo.setIssuedAt(token.get("issuedAt"));
            vo.setExpireAt(token.get("expireAt"));
            vo.setLoginTime(token.get("loginTime"));
            vo.setLastActiveAt(token.get("lastActiveAt"));
            return vo;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * 读取可空设备信息。
     * 非空属性统一转为文本，保留缺失值。
     */
    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

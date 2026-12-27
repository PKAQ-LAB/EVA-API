package org.pkaq.eva.auth.jwt.adapter.audit.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.auth.adapter.audit.entity.LoginLogEntity;
import org.pkaq.eva.auth.adapter.audit.mapper.LoginLogMapper;
import org.pkaq.eva.auth.adapter.audit.service.LoginLogReadAccess;
import org.pkaq.eva.auth.adapter.audit.service.LoginLogStorage;
import org.pkaq.eva.auth.audit.bo.LoginLogQueryBo;
import org.pkaq.eva.auth.audit.consts.LoginAuditConsts;
import org.pkaq.eva.auth.audit.vo.LoginLogVo;
import org.pkaq.eva.auth.jwt.spi.ILoginAudit;
import org.pkaq.eva.log.tenant.TenantLogContext;
import org.pkaq.eva.web.client.ClientInfo;
import org.pkaq.eva.web.client.ClientInfoResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 登录日志服务
 *
 * @author PKAQ
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LoginLogService implements ILoginAudit {
    /** 登录文件只保留技术标识和结果，不输出密码、令牌或设备指纹。 */
    private static final Logger FILE_LOG = LoggerFactory.getLogger("eva.audit.login");

    private static final String LOGIN_TYPE_PASSWORD = "PASSWORD";
    private static final String LOGIN_TYPE_LOGOUT = "LOGOUT";

    private static final int MAX_ACCOUNT_LENGTH = 100;

    private static final int MAX_FAIL_REASON_LENGTH = 400;

    private static final int MAX_IP_LENGTH = 64;

    private static final int MAX_USER_AGENT_LENGTH = 500;

    private static final int MAX_DEVICE_LENGTH = 64;

    private static final int MAX_MODEL_LENGTH = 128;

    private static final int MAX_RISK_FLAGS_LENGTH = 200;

    // 登录日志数据访问接口
    private final LoginLogMapper loginLogMapper;

    // 客户端设备与来源解析器
    private final ClientInfoResolver clientInfoResolver;

    // 登录日志读写事务与数据源管理
    private final LoginLogStorage storage;

    // 审计日志读取权限校验器
    private final LoginLogReadAccess readAccess;

    /**
     * 根据ID获取登录日志详情
     * 先通过审计访问校验，再把历史记录转换成详情视图。
     *
     * @param id 登录日志ID
     * @return 登录日志详情
     */
    public LoginLogVo get(Long id) {
        return readAccess.read("/monitor/log/login/get/" + id, null,
                () -> toVo(loginLogMapper.selectHistoryDetail(id)));
    }

    /**
     * 分页查询登录日志
     * 补齐查询参数并校验租户范围，返回当前页的事件快照。
     *
     * @param queryBo 查询参数
     * @return 登录日志分页列表
     */
    public IPage<LoginLogVo> list(LoginLogQueryBo queryBo) {
        LoginLogQueryBo safeQueryBo = queryBo == null ? new LoginLogQueryBo() : queryBo;
        return readAccess.read("/monitor/log/login/list", safeQueryBo.getTargetTenantId(), () -> {
            return loginLogMapper.selectHistoryPage(
                    new Page<>(safeQueryBo.getPageNo(), safeQueryBo.getPageSize()), safeQueryBo).convert(this::toVo);
        });
    }

    /**
     * 保存登录成功日志
     * 保存已认证身份、登录时姓名及设备信息，并关联本次会话。
     *
     * @param request 请求对象
     * @param tenantId 可信租户标识
     * @param userId 登录用户标识
     * @param account 登录账号
     * @param sessionId 登录会话标识
     */
    @Override
    public void saveSuccess(HttpServletRequest request, Long tenantId, Long userId, String account, String sessionId) {
        saveSuccess(request, tenantId, userId, account, sessionId, null);
    }

    /**
     * 登录时记录服务端认证档案的真实姓名，不使用展示名的昵称或账号回退值。
     * 保存已认证身份、登录时姓名及设备信息，并关联本次会话。
     */
    @Override
    public void saveSuccess(HttpServletRequest request, Long tenantId, Long userId, String account,
                            String sessionId, String userName) {
        LoginLogEntity entity = buildBaseLog(request);
        entity.setUserName(userName == null || userName.isBlank() ? null : userName.strip());
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setAccount(limit(account, MAX_ACCOUNT_LENGTH));
        entity.setSessionId(limit(sessionId, MAX_DEVICE_LENGTH));
        entity.setSuccess(Boolean.TRUE);
        TenantLogContext.runWithTenant(tenantId,
                () -> FILE_LOG.info("login success tenantId={} userId={}", tenantId, userId));
        write(() -> {
            entity.setRiskFlags(limit(resolveRiskFlags(entity), MAX_RISK_FLAGS_LENGTH));
            save(entity);
        });
    }

    /**
     * 保存登录失败日志
     * 从请求提取可确认的账号和租户信息，保留失败原因。
     *
     * @param request 请求对象
     * @param failReason 失败原因
     */
    public void saveFailure(HttpServletRequest request, String failReason) {
        LoginLogEntity entity = buildBaseLog(request);
        entity.setTenantId(resolveTenantId(request));
        entity.setAccount(limit(resolveAccount(request), MAX_ACCOUNT_LENGTH));
        entity.setSuccess(Boolean.FALSE);
        entity.setFailReason(limit(failReason, MAX_FAIL_REASON_LENGTH));
        TenantLogContext.runWithTenant(entity.getTenantId(),
                () -> FILE_LOG.info("login failure tenantId={}", entity.getTenantId()));
        write(() -> save(entity));
    }

    /**
     * 保存主动退出日志。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     *
     * @param request 请求对象
     */
    public void saveLogout(HttpServletRequest request, String sessionId, String logoutReason) {
        CurrentUser currentUser = UserContext.currentOrNull();

        // 缺少登录身份时不生成退出记录
        if (currentUser == null) {
            return;
        }
        saveLogout(request, currentUser.getTenantId(), currentUser.getUserId(), currentUser.getAccount(),
                sessionId, logoutReason);
    }

    /**
     * 保存带可信Token身份的主动退出日志。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     */
    public void saveLogout(HttpServletRequest request,
                           Long tenantId,
                           Long userId,
                           String account,
                           String sessionId,
                           String logoutReason) {
        // 无法定位有效用户时跳过退出审计
        if (tenantId == null || userId == null || userId <= 0L) {
            return;
        }
        LoginLogEntity entity = buildBaseLog(request);
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setAccount(limit(account, MAX_ACCOUNT_LENGTH));
        entity.setSessionId(limit(sessionId, MAX_DEVICE_LENGTH));
        entity.setLoginType(LOGIN_TYPE_LOGOUT);
        entity.setSuccess(Boolean.TRUE);
        entity.setLogoutAt(LocalDateTime.now());
        entity.setLogoutReason(limit(logoutReason, MAX_DEVICE_LENGTH));
        TenantLogContext.runWithTenant(tenantId,
                () -> FILE_LOG.info("logout tenantId={} userId={}", tenantId, userId));
        write(() -> {
            // 按会话沿用登录时保存的真实姓名
            if (StringUtils.hasText(sessionId)) {
                entity.setUserName(loginLogMapper.getSessionUserName(tenantId, userId, sessionId));
            }
            doCloseSession(tenantId, userId, sessionId, logoutReason);
            save(entity);
        });
    }

    /**
     * 兼容未提供会话标识的注销调用。
     * 依据本次退出所对应的身份和会话关闭登录记录。
     */
    public void saveLogout(HttpServletRequest request) {
        saveLogout(request, null, "USER_LOGOUT");
    }

    /**
     * 关闭指定登录会话。
     * 核对租户、用户和会话标识，缺少定位条件时不做批量更新。
     */
    public void closeSession(Long tenantId, Long userId, String sessionId, String logoutReason) {
        // 缺少租户、用户或会话标识时不关闭登录记录
        if (tenantId == null || userId == null || !StringUtils.hasText(sessionId)) {
            return;
        }
        write(() -> doCloseSession(tenantId, userId, sessionId, logoutReason));
    }

    /**
     * 写入会话结束信息。
     * 只更新目标会话尚未关闭的登录记录，填写结束时间和原因。
     */
    private void doCloseSession(Long tenantId, Long userId, String sessionId, String logoutReason) {
        // 禁止用空会话编号更新登录记录
        if (!StringUtils.hasText(sessionId)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        var wrapper = Wrappers.<LoginLogEntity>lambdaUpdate()
                .eq(LoginLogEntity::getTenantId, tenantId)
                .eq(LoginLogEntity::getUserId, userId)
                .eq(LoginLogEntity::getSessionId, sessionId)
                .eq(LoginLogEntity::getLoginType, LOGIN_TYPE_PASSWORD)
                .isNull(LoginLogEntity::getLogoutAt)
                .set(LoginLogEntity::getLastActiveAt, now)
                .set(LoginLogEntity::getLogoutAt, now)
                .set(LoginLogEntity::getLogoutReason, limit(logoutReason, MAX_DEVICE_LENGTH));
        loginLogMapper.update(null, wrapper);
    }

    /**
     * refresh token轮换后更新登录日志中的会话标识。
     * 替换关联的会话标识，使后续退出仍能找到同一次登录。
     */
    public void rotateSession(Long tenantId, Long userId, String oldSessionId, String newSessionId) {
        // 无法确定新旧会话对应关系时跳过轮换
        if (tenantId == null || userId == null || !StringUtils.hasText(oldSessionId)
                || !StringUtils.hasText(newSessionId)) {
            return;
        }
        var wrapper = Wrappers.<LoginLogEntity>lambdaUpdate()
                .eq(LoginLogEntity::getTenantId, tenantId)
                .eq(LoginLogEntity::getUserId, userId)
                .eq(LoginLogEntity::getSessionId, oldSessionId)
                .eq(LoginLogEntity::getLoginType, LOGIN_TYPE_PASSWORD)
                .isNull(LoginLogEntity::getLogoutAt)
                .set(LoginLogEntity::getSessionId, newSessionId)
                .set(LoginLogEntity::getLastActiveAt, LocalDateTime.now());
        write(() -> loginLogMapper.update(null, wrapper));
    }

    /**
     * 关闭用户全部活动会话。
     * 按租户和用户限定范围，批量补齐仍在线记录的退出信息。
     */
    public void closeUserSessions(Long tenantId, Long userId, String logoutReason) {
        // 缺少租户或用户范围时禁止批量关闭会话
        if (tenantId == null || userId == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        var wrapper = Wrappers.<LoginLogEntity>lambdaUpdate()
                .eq(LoginLogEntity::getTenantId, tenantId)
                .eq(LoginLogEntity::getUserId, userId)
                .eq(LoginLogEntity::getLoginType, LOGIN_TYPE_PASSWORD)
                .isNull(LoginLogEntity::getLogoutAt)
                .set(LoginLogEntity::getLastActiveAt, now)
                .set(LoginLogEntity::getLogoutAt, now)
                .set(LoginLogEntity::getLogoutReason, limit(logoutReason, MAX_DEVICE_LENGTH));
        write(() -> loginLogMapper.update(null, wrapper));
    }

    /**
     * 保存登录审计事件。
     * 将整理好的登录记录交给日志映射器写入。
     */
    private void save(LoginLogEntity entity) {
        this.loginLogMapper.insert(entity);
    }

    /**
     * 隔离审计写入故障。
     * 通过日志存储执行独立写入，失败时保留诊断信息。
     */
    private void write(Runnable action) {
        try {
            // 必须在事务代理外捕获，包含提交阶段异常，避免审计失败影响认证或业务事务。
            storage.write(action);
        } catch (Exception exception) {
            log.warn("登录审计独立事务失败", exception);
        }
    }

    /**
     * 采集登录现场信息。
     * 解析客户端、网络地址和设备特征，构造登录事件的公共字段。
     */
    private LoginLogEntity buildBaseLog(HttpServletRequest request) {
        ClientInfo clientInfo = clientInfoResolver.resolve(request);
        LoginLogEntity entity = new LoginLogEntity();
        entity.setLoginType(LOGIN_TYPE_PASSWORD);
        entity.setIp(limit(clientInfo.ip(), MAX_IP_LENGTH));
        entity.setUserAgent(limit(clientInfo.userAgent(), MAX_USER_AGENT_LENGTH));
        entity.setDevice(limit(clientInfo.deviceType(), MAX_DEVICE_LENGTH));
        entity.setVersion(limit(clientInfo.clientVersion(), MAX_DEVICE_LENGTH));
        entity.setDeviceType(limit(clientInfo.deviceType(), MAX_DEVICE_LENGTH));
        entity.setDeviceModel(limit(clientInfo.deviceModel(), MAX_MODEL_LENGTH));
        entity.setOsName(limit(clientInfo.osName(), MAX_DEVICE_LENGTH));
        entity.setOsVersion(limit(clientInfo.osVersion(), MAX_DEVICE_LENGTH));
        entity.setBrowserName(limit(clientInfo.browserName(), MAX_DEVICE_LENGTH));
        entity.setBrowserVersion(limit(clientInfo.browserVersion(), MAX_DEVICE_LENGTH));
        entity.setDeviceFingerprint(clientInfo.fingerprint());
        entity.setLastActiveAt(LocalDateTime.now());
        entity.setUtcCreate(LocalDateTime.now());
        return entity;
    }

    /**
     * 提取登录账号。
     * 读取认证过程保留的账号，缺失时按请求上下文处理。
     */
    private String resolveAccount(HttpServletRequest request) {
        Object account = request.getAttribute(LoginAuditConsts.LOGIN_ACCOUNT_ATTRIBUTE);

        // 优先采用审计上下文中的非空账号
        if (account instanceof String accountValue && StringUtils.hasText(accountValue)) {
            return accountValue;
        }
        return null;
    }

    /**
     * 确定审计事件所属租户。
     * 优先使用认证阶段确认的租户信息，避免按账号名称推断。
     */
    private Long resolveTenantId(HttpServletRequest request) {
        Object tenantId = request.getAttribute(LoginAuditConsts.LOGIN_TENANT_ID_ATTRIBUTE);

        // 仅接受非负的租户编号
        if (tenantId instanceof Long value && value >= 0L) {
            return value;
        }
        return 0L;
    }

    /**
     * 控制审计字段长度。
     * 保留空值和未超长内容，只截取超过存储上限的部分。
     */
    private String limit(String value, int maxLength) {
        // 空值和未超长的日志字段保持原样
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    /**
     * 整理登录历史视图。
     * 映射事件发生时保存的用户资料、设备、时间和风险信息。
     */
    private LoginLogVo toVo(LoginLogEntity entity) {
        // 查询不到日志时不构造详情
        if (entity == null) {
            return null;
        }
        LoginLogVo vo = new LoginLogVo();
        vo.setId(entity.getId());
        vo.setTenantId(entity.getTenantId());
        vo.setUserId(entity.getUserId());
        vo.setAccount(entity.getAccount());
        vo.setUserName(entity.getUserName());
        vo.setLoginType(entity.getLoginType());
        vo.setSuccess(entity.getSuccess());
        vo.setFailReason(entity.getFailReason());
        vo.setIp(entity.getIp());
        vo.setUserAgent(entity.getUserAgent());
        vo.setDevice(entity.getDevice());
        vo.setVersion(entity.getVersion());
        vo.setSessionId(entity.getSessionId());
        vo.setDeviceType(entity.getDeviceType());
        vo.setDeviceModel(entity.getDeviceModel());
        vo.setOsName(entity.getOsName());
        vo.setOsVersion(entity.getOsVersion());
        vo.setBrowserName(entity.getBrowserName());
        vo.setBrowserVersion(entity.getBrowserVersion());
        vo.setDeviceFingerprint(entity.getDeviceFingerprint());
        vo.setRiskFlags(entity.getRiskFlags());
        vo.setLastActiveAt(entity.getLastActiveAt());
        vo.setLogoutAt(entity.getLogoutAt());
        vo.setLogoutReason(entity.getLogoutReason());
        vo.setUtcCreate(entity.getUtcCreate());
        return vo;
    }

    /**
     * 识别异常登录特征。
     * 结合客户端识别结果、既往设备及最近登录信息生成风险标记。
     */
    private String resolveRiskFlags(LoginLogEntity entity) {
        List<String> riskFlags = new ArrayList<>();

        // 标记无法识别客户端的登录请求
        if ("UNKNOWN".equals(entity.getUserAgent())) {
            riskFlags.add("UNKNOWN_CLIENT");
        }

        // 匿名失败记录缺少历史对比依据，仅保留已有风险标记
        if (entity.getUserId() == null) {
            return String.join(",", riskFlags);
        }
        Long knownDeviceCount = loginLogMapper.selectRiskDeviceCount(
                entity.getTenantId(), entity.getUserId(), entity.getDeviceFingerprint());

        // 没有该设备的登录历史时标记为新设备
        if (knownDeviceCount == null || 0L == knownDeviceCount) {
            riskFlags.add("NEW_DEVICE");
        }
        LoginLogEntity lastLogin = loginLogMapper.selectRiskLastLogin(entity.getTenantId(), entity.getUserId());

        // 与上次登录地址不同时记录地址变更风险
        if (lastLogin != null && !Objects.equals(lastLogin.getIp(), entity.getIp())) {
            riskFlags.add("IP_CHANGED");
        }
        return String.join(",", riskFlags);
    }
}

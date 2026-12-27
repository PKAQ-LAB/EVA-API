package org.pkaq.eva.auth.session.authentication.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.session.authentication.domain.AccountDetailsFactory;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.ITenantUserDetailsService;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * 认证用户明细服务
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Service
@RequiredArgsConstructor
public class AccountDetailsService implements ITenantUserDetailsService {

    // 账号有效性与认证状态查询接口
    private final IAccountQuery accountQuery;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 认证用户权限上下文构建服务
    private final AuthPermissionContextService permissionContextService;

    /**
     * 根据账号加载用户
     * 读取账号状态和角色资料，账号不存在时拒绝认证。
     *
     * @param account 账号/手机号/邮箱
     * @return UserDetails
     * @throws UsernameNotFoundException 用户不存在
     */
    @Override
    public UserDetails loadUserByUsername(String account) {
        var user = accountQuery.getAccount(account);
        AuthCodes.ACCOUNT_OR_PWD_ERROR.assertNotNull(user);
        ensureTenantAvailable(user);
        long tenantId = null == user.getTenantId() ? 0L : user.getTenantId();
        return AccountDetailsFactory.create(user, permissionContextService.findRoles(user.getId(), tenantId),
                permissionContextService.findProfile(user.getId(), tenantId));
    }

    /**
     * 在可信租户路由内加载账号及可选权限资料。
     * 在指定租户范围核对账号和授权状态后构建身份。
     * @param account 账号
     * @param tenantId 可信租户编号
     * @return 认证详情
     */
    @Override
    public UserDetails loadTenantUser(String account, Long tenantId) {
        var user = accountQuery.getTenantAccount(account);
        AuthCodes.ACCOUNT_OR_PWD_ERROR.assertNotNull(user);
        user.setTenantId(tenantId);
        return AccountDetailsFactory.create(user, permissionContextService.findRoles(user.getId(), tenantId),
                permissionContextService.findProfile(user.getId(), tenantId));
    }

    /**
     * 确认登录租户可用。
     * 阻止被冻结或授权已经到期的租户建立登录。
     */
    private void ensureTenantAvailable(AccountSnapshot user) {
        // 非租户部署跳过租户可用性检查
        if (!evaConfig.isSaasMode()) {
            return;
        }

        // 拒绝已被冻结租户的账号登录
        if (user.getTenantFrozen() == FrozenEnumm.FROZEN) {
            AuthCodes.LOGIN_TENANT_AUTH_EXPIRED.newException();
        }

        // 租户服务期限已过时拒绝登录
        if (user.getTenantExpirationDate() != null && user.getTenantExpirationDate().before(new java.util.Date())) {
            AuthCodes.LOGIN_TENANT_AUTH_EXPIRED.newException();
        }
    }
}

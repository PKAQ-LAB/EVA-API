package org.pkaq.core.auth.adapter.mybatis.user.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.adapter.mybatis.user.entity.AuthUserEntity;
import org.pkaq.core.auth.adapter.mybatis.user.mapper.AuthUserMapper;
import org.pkaq.core.auth.spi.IAccountQuery;
import org.pkaq.core.auth.spi.model.AccountSnapshot;
import org.pkaq.core.properties.EvaConfig;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

/**
 * 只读账号查询的 MyBatis 适配器。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Service
@RequiredArgsConstructor
public class AuthUserService implements IAccountQuery {

    // 登录账号认证信息数据访问接口
    private final AuthUserMapper authUserMapper;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 获取账号投影，不加载角色信息。
     * 依据登录名读取身份状态和认证信息。
     *
     * @param account 账号/手机号/邮箱
     * @return 用户信息
     */
    @Override
    public AccountSnapshot getAccount(String account) {
        AuthUserEntity user = new AuthUserEntity();
        user.setAccount(account);
        return toSnapshot(authUserMapper.getUserAccount(user));
    }

    /**
     * 获取已选择租户中的账号投影，不加载角色。
     * 使用当前租户数据源读取登录名对应的认证资料。
     *
     * @param account 账号、手机号或邮箱
     * @return 账号快照
     */
    @Override
    public AccountSnapshot getTenantAccount(String account) {
        AuthUserEntity user = new AuthUserEntity();
        user.setAccount(account);
        return toSnapshot(authUserMapper.getTenantUserAccount(user));
    }

    /**
     * 获取用户的权限版本号
     * 按账号标识获取当前版本，供凭据有效性校验。
     *
     * @param userId 用户ID
     * @return 权限版本号
     */
    public Long getPermVer(Long userId) {
        Long ver = authUserMapper.getPermVer(userId);
        return ver != null ? ver : 0L;
    }

    /**
     * 获取认证期用户状态。
     * 按部署模式读取账号状态，为登录和后续访问提供判断依据。
     *
     * @param userId 用户ID
     * @return 用户认证状态
     */
    @Override
    public AccountSnapshot getAccountState(Long userId) {
        // 无效用户编号不查询账号状态
        if (userId == null || userId <= 0) {
            return null;
        }
        AuthUserEntity authState = evaConfig.getTenant().isSchemaMode()
                ? authUserMapper.getTenantAuthState(userId)
                : authUserMapper.getAuthState(userId);
        return toSnapshot(authState);
    }

    /**
     * 构造账号身份快照。
     * 转换账号状态、凭据和权限版本，隔离持久化对象。
     */
    private AccountSnapshot toSnapshot(AuthUserEntity entity) {
        // 账号不存在时不创建身份快照
        if (null == entity) {
            return null;
        }
        AccountSnapshot snapshot = new AccountSnapshot();
        BeanUtils.copyProperties(entity, snapshot);
        return snapshot;
    }

    /**
     * 自增用户的权限版本号（角色变更时调用）
     * 递增账号的权限版本，使后续访问重新核实权限。
     *
     * @param userId 用户ID
     */
    public void incrementPermVer(Long userId) {
        authUserMapper.incrementPermVer(userId);
    }
}

package org.pkaq.eva.auth.adapter.user.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.auth.adapter.user.mapper.AuthAccountProfileMapper;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.model.AccountProfileSnapshot;
import org.springframework.stereotype.Service;

/**
 * 管理资料读取适配器。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Service
@RequiredArgsConstructor
public class MybatisAccountProfileQuery implements IAccountProfileQuery {
    // 用户档案数据访问接口
    private final AuthAccountProfileMapper profileMapper;

    /**
     * 获取账号管理资料。
     * 按账号标识取得可见的姓名、组织等资料，供构建登录身份。
     * @param accountId 账号编号
     * @return 可选管理资料
     */
    @Override
    public AccountProfileSnapshot findProfile(Long accountId) {
        // 无效账号编号不加载用户档案
        if (null == accountId || accountId <= 0L) {
            return null;
        }
        return profileMapper.findProfile(accountId, TenantContext.schemaName());
    }
}

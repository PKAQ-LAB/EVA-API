package org.pkaq.core.auth.adapter.mybatis.audit.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.adapter.mybatis.user.mapper.AuthAccountProfileMapper;
import org.pkaq.core.auth.audit.vo.LoginLogVo;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 仅对已授权的当页日志补充当前姓名，历史账号和原始日志保持原值。 */
@Service
@RequiredArgsConstructor
public class LoginLogNames {
    private final AuthAccountProfileMapper profiles;
    private final LoginLogStorage storage;
    private final ITenantAuthRouter router;
    private final EvaConfig config;

    /** 登录日志集中存储，账号 ID 只在所属租户内关联。 */
    public void fill(List<LoginLogVo> records) {
        Map<Long, List<LoginLogVo>> groups = records.stream()
                .filter(row -> row.getTenantId() != null && row.getTenantId() >= 0
                        && row.getUserId() != null && row.getUserId() > 0)
                .collect(Collectors.groupingBy(LoginLogVo::getTenantId));
        var tenant = config.getTenant();
        List<LoginLogVo> local = groups.remove(0L);
        if (local != null) {
            fillGroup(local, tenant.isSchemaMode() ? tenant.getCoreSchema() : tenant.getStandaloneSchema());
        }
        if (groups.isEmpty() || !tenant.isSchemaMode()) {
            return;
        }

        storage.requireRelations(tenant.getCoreSchema(), "sys_tenant");
        for (Long tenantId : profiles.listActiveLoginTenants(groups.keySet())) {
            router.execute(tenantId, () -> {
                String schema = TenantContext.schemaName();
                if (tenantId.equals(TenantContext.tenantId()) && !tenant.getCoreSchema().equals(schema)) {
                    fillGroup(groups.get(tenantId), schema);
                }
                return null;
            });
        }
    }

    private void fillGroup(List<LoginLogVo> records, String schema) {
        // search_path 包含核心库，私表缺失时禁止回退读取同 ID 的核心账号。
        storage.requireRelations(schema, "sys_account", "sys_account_profile");
        Set<Long> ids = records.stream().map(LoginLogVo::getUserId).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        for (AccountProfileSnapshot profile : profiles.listLoginProfiles(schema, ids)) {
            if (profile.getName() != null && !profile.getName().isBlank()) {
                names.put(profile.getAccountId(), profile.getName().strip());
            }
        }
        records.forEach(row -> row.setUserName(names.get(row.getUserId())));
    }
}

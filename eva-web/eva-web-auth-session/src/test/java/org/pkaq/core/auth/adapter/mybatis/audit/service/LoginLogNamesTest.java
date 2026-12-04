package org.pkaq.core.auth.adapter.mybatis.audit.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.junit.jupiter.api.Test;
import org.pkaq.core.auth.adapter.mybatis.user.mapper.AuthAccountProfileMapper;
import org.pkaq.core.auth.audit.vo.LoginLogVo;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** 登录历史的姓名按授权结果批量加载，不以账号字符串补猜。 */
class LoginLogNamesTest {
    private final AuthAccountProfileMapper profiles = mock(AuthAccountProfileMapper.class);
    private final LoginLogStorage storage = mock(LoginLogStorage.class);
    private final ITenantAuthRouter router = mock(ITenantAuthRouter.class);
    private final EvaConfig config = new EvaConfig();
    private final LoginLogNames names = new LoginLogNames(profiles, storage, router, config);

    @Test
    void loadsDistinctIdsOnceAndPreservesUnknownAccounts() {
        var first = row(0L, 7L);
        var duplicate = row(0L, 7L);
        var missing = row(0L, 8L);
        var unknown = row(0L, null);
        var blank = row(0L, 9L);
        var ids = Set.of(7L, 8L, 9L);
        when(profiles.listLoginProfiles("eva", ids)).thenReturn(List.of(profile(7L, " 李明 "), profile(9L, "  ")));
        names.fill(List.of(first, duplicate, missing, unknown, blank));
        assertEquals("李明", first.getUserName());
        assertEquals("李明", duplicate.getUserName());
        assertNull(missing.getUserName());
        assertNull(unknown.getUserName());
        assertNull(blank.getUserName());
        assertEquals("original", unknown.getAccount());
        verify(profiles).listLoginProfiles("eva", ids);
        verifyNoMoreInteractions(profiles);
        verifyNoInteractions(router);
    }

    @Test
    void sameAccountIdStaysInItsOwnSchemaAndInactiveTenantIsSkipped() {
        config.getTenant().setEnable(true);
        config.getTenant().setMode("schema");
        var core = row(0L, 7L);
        var one = row(1L, 7L);
        var two = row(2L, 7L);
        var inactive = row(3L, 7L);
        when(profiles.listActiveLoginTenants(Set.of(1L, 2L, 3L))).thenReturn(List.of(1L, 2L));
        doAnswer(call -> {
            Long id = call.getArgument(0);
            TenantContext.bind(id, "tenant_" + id);
            try {
                return ((Supplier<?>) call.getArgument(1)).get();
            } finally {
                TenantContext.clear();
            }
        }).when(router).execute(anyLong(), any());
        when(profiles.listLoginProfiles("eva_core", Set.of(7L))).thenReturn(List.of(profile(7L, "平台")));
        when(profiles.listLoginProfiles("tenant_1", Set.of(7L))).thenReturn(List.of(profile(7L, "甲")));
        when(profiles.listLoginProfiles("tenant_2", Set.of(7L))).thenReturn(List.of(profile(7L, "乙")));
        names.fill(List.of(core, one, two, inactive));
        assertEquals("平台", core.getUserName());
        assertEquals("甲", one.getUserName());
        assertEquals("乙", two.getUserName());
        assertNull(inactive.getUserName());
        verify(storage).requireRelations("tenant_1", "sys_account", "sys_account_profile");
        verify(storage).requireRelations("tenant_2", "sys_account", "sys_account_profile");
    }

    @Test
    void noLookupForUnidentifiedFailuresOrForeignStandaloneRows() {
        names.fill(List.of(row(0L, null), row(null, 7L), row(1L, 7L), row(0L, 0L)));
        verifyNoInteractions(profiles, storage, router);
    }

    @Test
    void bindsSchemaAndIdsInTheMapperStatement() throws IOException {
        var configuration = new MybatisConfiguration();
        String resource = "mapper/AuthAccountProfile.xml";
        try (var input = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        String namespace = AuthAccountProfileMapper.class.getName() + ".";
        var query = configuration.getMappedStatement(namespace + "listLoginProfiles")
                .getBoundSql(Map.of("schema", "tenant_1", "ids", Set.of(1L, 2L)));
        assertEquals(3, query.getParameterMappings().size());
        assertEquals("schema", query.getParameterMappings().getFirst().getProperty());
        assertTrue(query.getSql().contains("JOIN SYS_ACCOUNT account"));
        assertTrue(query.getSql().contains("COALESCE(account.DELETED, 0) = 0"));
        assertEquals(2, configuration.getMappedStatement(namespace + "listActiveLoginTenants")
                .getBoundSql(Map.of("ids", Set.of(1L, 2L))).getParameterMappings().size());
    }

    private LoginLogVo row(Long tenant, Long id) {
        var log = new LoginLogVo();
        log.setTenantId(tenant);
        log.setUserId(id);
        log.setAccount("original");
        return log;
    }

    private AccountProfileSnapshot profile(Long id, String name) {
        var snapshot = new AccountProfileSnapshot();
        snapshot.setAccountId(id);
        snapshot.setName(name);
        return snapshot;
    }
}

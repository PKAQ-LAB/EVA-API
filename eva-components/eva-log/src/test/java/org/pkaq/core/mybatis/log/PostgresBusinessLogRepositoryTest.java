package org.pkaq.core.mybatis.log;

import org.junit.jupiter.api.Test;
import org.pkaq.core.constant.AccessConstants;
import org.pkaq.core.log.base.BizLogEntity;
import org.pkaq.core.log.bo.LogQueryBo;
import org.pkaq.core.mybatis.log.mapper.BusinessLogMapper;
import org.pkaq.core.mybatis.log.entity.MybatisBizLogEntity;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.context.CurrentUser;
import org.pkaq.core.context.UserContext;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.reset;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;

/**
 * 业务日志读取边界回归。
 * @author PKAQ
 * @date 2026-10-23
 */
class PostgresBusinessLogRepositoryTest {
    private final BusinessLogMapper mapper = mock(BusinessLogMapper.class);
    private final EvaConfig config = new EvaConfig();
    private final PostgresBusinessLogRepository repository = new PostgresBusinessLogRepository(mapper, config);

    @Test
    void deniesMissingAndRestrictedIdentityBeforeListCountDetailOrArchiveQuery() {
        config.getDataPermission().setEnable(true);
        assertThrows(RuntimeException.class, () -> repository.get("invalid"));
        assertThrows(RuntimeException.class, () -> repository.list(null));
        for (String code : Arrays.asList(null, "", "unknown", "0001", "0002", "0003", "0004", "0005", "0006", "0007")) {
            CurrentUser user = user().setDataScopes(List.of(new CurrentUser.DataScope(code, List.of())));
            UserContext.runWith(user, () -> {
                assertThrows(RuntimeException.class, () -> repository.get("1"));
                assertThrows(RuntimeException.class, () -> repository.list(new LogQueryBo()));
            });
        }
        for (CurrentUser user : List.of(user().setUserId(0L), user().setTenantId(-1L),
                user().setDataScopes(null), user().setDataScopes(List.of()))) {
            UserContext.runWith(user, () -> assertThrows(RuntimeException.class, () -> repository.list(null)));
        }
        verifyNoInteractions(mapper);
    }

    @Test
    void keepsTrustedTenantForDetailCountAndBothArchiveModes() {
        config.setMode(AccessConstants.MODE_SAAS);
        for (boolean archived : List.of(true, false)) {
            reset(mapper);
            LogQueryBo query = new LogQueryBo();
            query.setTargetTenantId(99L);
            query.setIncludeArchived(archived);
            UserContext.runWith(user(), () -> {
                repository.list(query);
                repository.get("1");
            });
            verify(mapper).selectLogById(1L, 12L);
            verify(mapper).countLogs(eq(12L), anyString(), anyString(), eq(false),
                    isNull(), isNull(), isNull(), isNull(), eq(archived));
            verify(mapper).selectLogPage(eq(12L), anyString(), anyString(), eq(false),
                    isNull(), isNull(), isNull(), isNull(),
                    eq(archived), eq(0L), eq((long) query.getPageSize()));
        }
    }

    /**
     * 区分数据范围与跨租户权限。
     * 即使拥有全部数据范围和同名角色，业务租户也只能查询本租户日志。
     */
    @Test
    void keepsStandaloneAndExistingPlatformTargetRulesWithMixedAllScope() {
        config.setMode(AccessConstants.MODE_STANDALONE);
        UserContext.runWith(user(), () -> repository.get("1"));
        verify(mapper).selectLogById(1L, 0L);
        reset(mapper);
        config.setMode(AccessConstants.MODE_PLATFORM);
        CurrentUser admin = user().setApplicationMode(config.getMode()).setTenantId(0L).setRolesMap(java.util.Map.of(1L,
                        new CurrentUser.GrantedRoles("平台管理员", AccessConstants.ADMIN_ROLE_NAME)))
                .setDataScopes(Arrays.asList(null, new CurrentUser.DataScope("0007", List.of()),
                        new CurrentUser.DataScope("0000", List.of())));
        CurrentUser tenant = user().setApplicationMode(config.getMode()).setRolesMap(admin.getRolesMap())
                .setDataScopes(admin.getDataScopes());

        // 分别验证全局查询和指定租户查询
        for (Long target : Arrays.asList(null, 23L)) {
            reset(mapper);
            LogQueryBo query = new LogQueryBo();
            query.setTargetTenantId(target);
            UserContext.runWith(admin, () -> repository.list(query));
            verify(mapper).countLogs(eq(target), anyString(), anyString(), eq(false),
                    isNull(), isNull(), isNull(), isNull(), eq(true));
            reset(mapper);
            UserContext.runWith(tenant, () -> repository.list(query));
            verify(mapper).countLogs(eq(12L), anyString(), anyString(), eq(false),
                    isNull(), isNull(), isNull(), isNull(), eq(true));
        }
    }

    @Test
    void keepsAnonymousBusinessLogWrites() {
        repository.save(new BizLogEntity());
        verify(mapper).insert(any(MybatisBizLogEntity.class));
    }

    private CurrentUser user() {
        return new CurrentUser().setUserId(11L).setTenantId(12L)
                .setDataScopes(List.of(new CurrentUser.DataScope("0000", List.of())));
    }
}

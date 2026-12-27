package org.pkaq.eva.log.exception;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.mvc.bo.DateRangeBo;
import org.pkaq.eva.log.base.ErrorIncident;
import org.pkaq.eva.log.exception.entity.ErrorIncidentEntity;
import org.pkaq.eva.log.exception.mapper.ErrorIncidentMapper;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;

/**
 * MyBatis 错误日志租户隔离测试。
 *
 * @author PKAQ
 */
@ExtendWith(MockitoExtension.class)
class PostgresErrorIncidentRepositoryTest {
    @Mock
    private ErrorIncidentMapper errorIncidentMapper;

    private EvaConfig evaConfig;

    private PostgresErrorIncidentRepository repository;

    /**
     * 初始化被测服务。
     */
    @BeforeEach
    void setUp() {
        this.evaConfig = new EvaConfig();
        this.evaConfig.getDataPermission().setEnable(true);
        this.repository = new PostgresErrorIncidentRepository(this.errorIncidentMapper, this.evaConfig);
    }

    /**
     * 已登录用户只能读取当前租户的错误日志。
     */
    @Test
    void shouldFilterGetByCurrentTenant() {
        this.evaConfig.setMode(AccessConstants.MODE_SAAS);

        UserContext.runWith(allUser(12L), () -> this.repository.get("error-1"));

        assertTenantValue(captureGetWrapper(), 12L);
    }

    /**
     * 未登录请求不得省略租户过滤。
     */
    @Test
    void shouldDenyUnauthenticatedGet() {
        this.evaConfig.setMode(AccessConstants.MODE_PLATFORM);

        assertThrows(RuntimeException.class, () -> this.repository.get("error-1"));
        assertThrows(RuntimeException.class, () -> this.repository.list(new DateRangeBo(), 1, 10));
        verifyNoInteractions(errorIncidentMapper);
    }

    /**
     * 单机模式必须固定使用零号租户。
     */
    @Test
    void shouldUseTenantZeroInStandaloneMode() {
        this.evaConfig.setMode(AccessConstants.MODE_STANDALONE);

        UserContext.runWith(allUser(9L), () -> this.repository.get("error-1"));

        assertTenantValue(captureGetWrapper(), 0L);
    }

    /**
     * 列表查询必须使用当前可信租户。
     */
    @Test
    void shouldFilterListByCurrentTenant() {
        this.evaConfig.setMode(AccessConstants.MODE_SAAS);

        UserContext.runWith(allUser(34L),
                () -> this.repository.list(new DateRangeBo(), 1, 10));

        @SuppressWarnings({"rawtypes", "unchecked"})
        ArgumentCaptor<QueryWrapper<ErrorIncidentEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(this.errorIncidentMapper).selectPage(any(), captor.capture());
        assertTenantValue(captor.getValue(), 34L);
    }

    @Test
    void shouldRejectRestrictedAndUnknownScopesBeforeAnyQuery() {
        for (String code : List.of("0001", "0002", "0003", "0004", "0005", "0006", "0007", "unknown")) {
            CurrentUser user = allUser(12L).setDataScopes(List.of(new CurrentUser.DataScope(code, List.of())));
            UserContext.runWith(user, () -> {
                assertThrows(RuntimeException.class, () -> repository.get("1"));
                assertThrows(RuntimeException.class, () -> repository.list(new DateRangeBo(), 1, 10));
            });
        }
        verifyNoInteractions(errorIncidentMapper);
    }

    private CurrentUser allUser(long tenantId) {
        return new CurrentUser().setUserId(11L).setTenantId(tenantId)
                .setDataScopes(List.of(new CurrentUser.DataScope("0000", List.of())));
    }

    @Test
    void usesExclusiveNextLocalDayForSelectedEndAndKeepsTenantAndInclusiveBegin() throws Exception {
        evaConfig.setMode(AccessConstants.MODE_SAAS);
        DateRangeBo bo = new DateRangeBo();
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd");
        bo.setBegin(format.parse("2026-12-31"));
        bo.setEnd(format.parse("2026-12-31"));

        UserContext.runWith(allUser(34L), () -> repository.list(bo, 1, 10));

        @SuppressWarnings({"rawtypes", "unchecked"})
        ArgumentCaptor<QueryWrapper<ErrorIncidentEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(errorIncidentMapper).selectPage(any(), captor.capture());
        QueryWrapper<ErrorIncidentEntity> wrapper = captor.getValue();
        assertTrue(wrapper.getSqlSegment().contains("request_time < "));
        assertTrue(wrapper.getSqlSegment().contains("request_time >= "));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("2027-01-01 00:00:00"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("2026-12-31 00:00:00"));
        assertTenantValue(wrapper, 34L);
    }

    /**
     * 保存错误事件必须使用指纹聚合写入。
     */
    @Test
    void shouldUpsertIncidentByFingerprint() {
        ErrorIncident incident = new ErrorIncident();
        incident.setTenantId(21L);
        incident.setFingerprint("fingerprint");

        this.repository.save(incident);

        ArgumentCaptor<ErrorIncidentEntity> captor = ArgumentCaptor.forClass(ErrorIncidentEntity.class);
        verify(this.errorIncidentMapper).upsert(captor.capture());
        assertEquals("fingerprint", captor.getValue().getFingerprint());
        assertTrue(captor.getValue().getId() > 0L);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private QueryWrapper<ErrorIncidentEntity> captureGetWrapper() {
        ArgumentCaptor<QueryWrapper<ErrorIncidentEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(this.errorIncidentMapper).selectOne(captor.capture());
        return captor.getValue();
    }

    private void assertTenantValue(QueryWrapper<ErrorIncidentEntity> wrapper, long tenantId) {
        assertTrue(wrapper.getSqlSegment().toLowerCase().contains("tenant_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
    }
}

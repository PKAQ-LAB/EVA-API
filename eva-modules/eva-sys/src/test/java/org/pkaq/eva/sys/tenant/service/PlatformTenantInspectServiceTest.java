package org.pkaq.eva.sys.tenant.service;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.constant.PlatformCapabilities;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.tenant.TargetTenantExecutor;
import org.pkaq.eva.sys.organization.convert.OrganizationConvert;
import org.pkaq.eva.sys.organization.mapper.OrganizationMapper;
import org.pkaq.eva.sys.role.convert.RoleConvert;
import org.pkaq.eva.sys.role.mapper.RoleMapper;
import org.pkaq.eva.sys.tenant.mapper.TenantMapper;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 平台跨租户查看身份矩阵测试。
 *
 * @author PKAQ
 */
@ExtendWith(MockitoExtension.class)
class PlatformTenantInspectServiceTest {
    @Mock
    private TenantMapper tenantMapper;
    @Mock
    private OrganizationMapper organizationMapper;
    @Mock
    private OrganizationConvert organizationConvert;
    @Mock
    private RoleMapper roleMapper;
    @Mock
    private RoleConvert roleConvert;
    @Mock
    private TargetTenantExecutor targetTenantExecutor;

    private EvaConfig evaConfig;
    private PlatformTenantInspectService service;

    @BeforeEach
    void setUp() {
        this.evaConfig = new EvaConfig();
        this.evaConfig.setMode(AccessConstants.MODE_PLATFORM);
        this.service = new PlatformTenantInspectService(this.evaConfig, this.tenantMapper,
                this.organizationMapper, this.organizationConvert, this.roleMapper,
                this.roleConvert, this.targetTenantExecutor);
    }

    @Test
    void permitsPlatformTenantInspector() {
        when(this.tenantMapper.selectList(any())).thenReturn(Collections.emptyList());

        UserContext.runWith(platformInspector(), () ->
                assertDoesNotThrow(() -> this.service.listTenantOptions()));
    }

    @Test
    void rejectsPlatformUserWithoutCapability() {
        CurrentUser user = platformInspector().setCapabilities(Collections.emptySet());

        UserContext.runWith(user, () -> assertThrows(SecurityException.class,
                () -> this.service.listTenantOptions()));
    }

    @Test
    void rejectsTenantRoleAdminEvenWithCapability() {
        CurrentUser tenantAdmin = platformInspector().setTenantId(101L);

        UserContext.runWith(tenantAdmin, () -> assertThrows(SecurityException.class,
                () -> this.service.listTenantOptions()));
    }

    @Test
    void rejectsInspectorOutsidePlatformMode() {
        this.evaConfig.setMode(AccessConstants.MODE_STANDALONE);

        UserContext.runWith(platformInspector(), () -> assertThrows(SecurityException.class,
                () -> this.service.listTenantOptions()));
    }

    private CurrentUser platformInspector() {
        return new CurrentUser()
                .setTenantId(0L)
                .setRolesMap(Map.of(1L,
                        new CurrentUser.GrantedRoles("平台管理员", AccessConstants.ADMIN_ROLE_NAME)))
                .setCapabilities(Set.of(PlatformCapabilities.TENANT_INSPECT));
    }
}

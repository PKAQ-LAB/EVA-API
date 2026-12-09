package org.pkaq.core.auth.adapter.mybatis.audit.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.authorization.service.ResourceAuthorizationService;
import org.pkaq.core.auth.spi.IOpenApiAuditAdministratorQuery;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mybatis.log.LoginLogQueryScope;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Supplier;

/**
 * 历史登录日志常驻资格；角色快照、ALL 与权限开关不能替代管理员关系。
 * @author PKAQ
 * @date 2026-10-30
 */
@Service
@RequiredArgsConstructor
public class LoginLogReadAccess {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 登录日志读写事务与数据源管理
    private final LoginLogStorage storage;

    // 有效管理员身份查询接口
    private final IOpenApiAuditAdministratorQuery administratorQuery;

    // 按可信租户切换认证数据来源的路由器
    private final ITenantAuthRouter tenantAuthRouter;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // 资源访问权限校验服务
    private final ResourceAuthorizationService resourceAuthorizationService;

    /**
     * 校验管理员及目标范围后，执行同步固定租户读取。
     * 核实管理员资格和资源访问权，再按可信租户范围执行查询。
     */
    public <T> T read(String path, Long targetTenantId, Supplier<T> action) {
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        boolean standalone = evaConfig.isStandaloneMode() && !evaConfig.getTenant().isSchemaMode();
        boolean schema = evaConfig.getTenant().isSchemaMode()
                && (evaConfig.isPlatformMode() || evaConfig.isSaasMode());

        // 拒绝身份无效或部署模式不匹配的登录日志查询
        if (user == null || user.getUserId() <= 0L || user.getTenantId() < 0L
                || !standalone && !schema || standalone && user.getTenantId() != 0L
                || schema && user.getTenantId() == 0L && !evaConfig.isPlatformMode()
                || targetTenantId != null && targetTenantId < 0L) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        Long incomingTenant = TenantContext.tenantId();
        String incomingSchema = TenantContext.schemaName();

        // 阻止请求租户与登录身份不一致时读取日志
        if (incomingTenant != null && incomingTenant != user.getTenantId()) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        boolean global = schema && user.getTenantId() == 0L;
        Long filter = global ? targetTenantId : Long.valueOf(user.getTenantId());

        // 非全局管理员只能查询本租户的记录
        if (!global && targetTenantId != null && !targetTenantId.equals(filter)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        return storage.read(() -> {
            // 按单体或平台模式核验零租户的日志来源
            if (user.getTenantId() == 0L) {
                String expected = standalone ? evaConfig.getTenant().getStandaloneSchema()
                        : evaConfig.getTenant().getCoreSchema();

                // 拒绝与预期日志来源不符的数据库上下文
                if (incomingSchema != null && !expected.equals(incomingSchema)) {
                    CommonCodes.PERMISSION_DENY.newException();
                }
                storage.requireRelations(expected, "sys_account", "sys_roleuser_ref", "sys_role");

                // 查询历史登录记录前确认管理员资格仍然有效
                if (!administratorQuery.isActiveAdministrator(user.getUserId())) {
                    CommonCodes.PERMISSION_DENY.newException();
                }
                requireResource(user, path);
            } else {
                storage.requireRelations(evaConfig.getTenant().getCoreSchema(), "sys_tenant");
                tenantAuthRouter.execute(user.getTenantId(), () -> {
                    String privateSchema = TenantContext.schemaName();

                    // 确认租户路由与登录身份和原始请求一致
                    if (!Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())
                            || incomingSchema != null && !incomingSchema.equals(privateSchema)) {
                        CommonCodes.PERMISSION_DENY.newException();
                    }
                    storage.requireRelations(privateSchema, "sys_account", "sys_roleuser_ref", "sys_role");
                    Boolean administrator = jdbcTemplate.queryForObject("""
                            SELECT EXISTS (
                                SELECT 1 FROM SYS_ACCOUNT account
                                JOIN SYS_ROLEUSER_REF membership ON membership.USER_ID = account.ID
                                JOIN SYS_ROLE role ON role.ID = membership.ROLE_ID
                                WHERE account.ID = ? AND account.DELETED = 0 AND account.FROZEN IN (0, 9999)
                                  AND role.CODE = 'TENANT_ADMIN' AND role.DELETED = 0 AND role.FROZEN = 9999
                            )
                            """, Boolean.class, user.getUserId());

                    // 租户管理员身份未经确认时拒绝查询
                    if (!Boolean.TRUE.equals(administrator)) {
                        CommonCodes.PERMISSION_DENY.newException();
                    }
                    requireResource(user, path);
                    return null;
                });
            }
            return LoginLogQueryScope.read(filter, action);
        });
    }

    /**
     * 校验登录日志接口权限。
     * 按当前身份和请求路径检查读取资格，拒绝越权查询。
     */
    private void requireResource(ThreadUser user, String path) {
        List<Long> roles = user.getRolesMap() == null ? List.of() : List.copyOf(user.getRolesMap().keySet());

        // 开启资源鉴权后还须具备当前日志接口的访问权
        if (evaConfig.getResourcePermission().isEnable()
                && !resourceAuthorizationService.hasPermission(user.getTenantId(), roles, "GET", path)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }
}

package org.pkaq.eva.auth.authorization.service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.constant.PlatformCapabilities;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.spi.IAccountProfileQuery;
import org.pkaq.eva.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.spi.model.RoleSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 根据已认证的账号构建本次请求的权限上下文。
 *
 * @author PKAQ
 * @date 2026-10-07
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthPermissionContextService {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 用户权限快照查询接口
    private final IPermissionSnapshotQuery permissionQuery;

    // 租户认证数据路由器
    private final ITenantAuthRouter tenantRouter;

    // 账号档案查询接口
    private final IAccountProfileQuery profileQuery;

    /**
     * 仅管理权限应用加载可选管理资料，纯认证不读取资料表。
     * 仅在权限功能需要时按租户读取账号档案。
     * @param accountId 账号编号
     * @param tenantId 可信租户编号
     * @return 可选资料
     */
    public AccountProfileSnapshot findProfile(long accountId, long tenantId) {
        // 无需权限上下文时省略用户档案查询
        if (!isPermissionContextRequired()) {
            return null;
        }
        return evaConfig.getTenant().isSchemaMode()
                ? tenantRouter.execute(tenantId, () -> profileQuery.findProfile(accountId))
                : profileQuery.findProfile(accountId);
    }

    /**
     * 判断是否加载权限上下文。
     * 资源或数据权限任一开启即需要查询。
     */
    private boolean isPermissionContextRequired() {
        return evaConfig.getResourcePermission().isEnable() || evaConfig.getDataPermission().isEnable()
                || evaConfig.isPlatformMode();
    }

    /**
     * 按可信租户读取当前账号的有效角色。
     * 权限及平台能力按需加载，纯认证应用可单独开启角色查询。
     * @param userId 用户编号
     * @param tenantId 可信租户编号
     * @return 角色快照
     */
    public List<RoleSnapshot> findRoles(long userId, long tenantId) {
        // 无效身份和未启用角色查询的纯认证应用不访问授权表
        if (userId <= 0L || tenantId < 0L || !evaConfig.getAuth().isAuthenticationEnabled()
                || (!isPermissionContextRequired() && !evaConfig.getAuth().getAuthentication().isLoadRoles())) {
            return List.of();
        }
        List<RoleSnapshot> roles = evaConfig.getTenant().isSchemaMode()
                ? tenantRouter.execute(tenantId, () -> permissionQuery.findRoles(userId))
                : permissionQuery.findRoles(userId);
        return null == roles ? List.of() : roles.stream().filter(Objects::nonNull)
                .filter(role -> null != role.getId() && role.getId() > 0L)
                .filter(role -> null == role.getDeleted() || 0L == role.getDeleted())
                .filter(role -> matchesRoleScope(role.getCode(), tenantId)).toList();
    }

    /**
     * 校验内置角色的适用范围。
     * 登录、刷新和请求认证共用此判断，避免同名角色进入其他范围的授权集合。
     */
    private boolean matchesRoleScope(String code, long tenantId) {
        // 系统管理员仅适用于单体或平台的零租户账号
        if (AccessConstants.ADMIN_ROLE_NAME.equals(code)) {
            return 0L == tenantId && (evaConfig.isPlatformMode() || evaConfig.isStandaloneMode());
        }

        // 租户管理员只能来自已经路由的业务租户
        if (AccessConstants.TENANT_ADMIN_ROLE_NAME.equals(code)) {
            return tenantId > 0L && evaConfig.getTenant().isSchemaMode()
                    && (evaConfig.isSaasMode() || evaConfig.isPlatformMode());
        }
        return true;
    }

    /**
     * 构建当前用户快照，数据范围仅在数据权限启用时解析。
     * 组合账号、角色、档案及数据范围供本次请求复用。
     *
     * @param userId 用户编号
     * @param tenantId 租户编号
     * @param account 登录账号
     * @param authState 可信服务端状态
     * @return 请求上下文
     */
    public CurrentUser buildUser(long userId, long tenantId, String account, AccountSnapshot authState) {
        List<RoleSnapshot> roles = findRoles(userId, tenantId);
        AccountProfileSnapshot profile = findProfile(userId, tenantId);
        Map<Long, CurrentUser.GrantedRoles> rolesMap = roles.stream()
                .collect(Collectors.toMap(RoleSnapshot::getId,
                        role -> new CurrentUser.GrantedRoles(role.getName(), role.getCode()),
                        (first, second) -> first, LinkedHashMap::new));
        boolean platformAdmin = evaConfig.isPlatformMode() && 0L == tenantId
                && rolesMap.values().stream()
                .anyMatch(role -> AccessConstants.ADMIN_ROLE_NAME.equals(role.getCode()));
        List<CurrentUser.DataScope> dataScopes = evaConfig.getDataPermission().isEnable()
                ? roles.stream()
                .map(role -> new CurrentUser.DataScope(role.getDataScope(), parseOrgIds(role.getDataOrgIds()))).toList()
                : List.of();

        // 存在指定岗位范围时批量核对登录人的岗位资格
        if (evaConfig.getDataPermission().isEnable()
                && roles.stream().anyMatch(role -> "0006".equals(role.getDataScope()))) {
            Map<Long, List<Long>> eligible;
            try {
                eligible = evaConfig.getTenant().isSchemaMode()
                        ? tenantRouter.execute(tenantId, () -> permissionQuery.findEligiblePostScopes(userId))
                        : permissionQuery.findEligiblePostScopes(userId);
            } catch (RuntimeException exception) {
                // 资格来源不可验证时只撤去0006贡献，不记录配置或回退其它来源。
                eligible = Map.of();
            }

            // 按角色顺序把岗位资格对应到各自的数据范围
            for (int index = 0; index < roles.size(); index++) {
                RoleSnapshot role = roles.get(index);

                // 仅指定岗位角色使用实际命中的岗位授权
                if ("0006".equals(role.getDataScope())) {
                    CurrentUser.DataScope scope = dataScopes.get(index);
                    List<Long> posts = eligible == null ? null : eligible.get(role.getId());
                    scope.setPostIds(posts == null ? List.of() : posts);
                    scope.setPostEligible(role.getDeleted() != null && role.getDeleted() == 0L
                            && posts != null && !posts.isEmpty());
                }
            }
        }
        return new CurrentUser().setUserId(userId).setTenantId(tenantId).setAccount(account)
                .setApplicationMode(evaConfig.getMode())
                .setName(null != profile && StringUtils.hasText(profile.getName()) ? profile.getName()
                        : StringUtils.hasText(authState.getNickName()) ? authState.getNickName() : account)
                .setDeptId(null == profile || null == profile.getDeptId() ? 0L : profile.getDeptId())
                .setRoles(rolesMap.keySet().stream().map(String::valueOf).toArray(String[]::new))
                .setRolesMap(rolesMap).setDataScopes(dataScopes)
                .setCapabilities(platformAdmin ? Set.of(PlatformCapabilities.TENANT_INSPECT) : Set.of());
    }

    /**
     * 解析指定组织范围。
     * 拆分部门编号并排除空白与非法值。
     */
    private List<Long> parseOrgIds(String value) {
        // 未指定组织时返回空的组织范围
        if (null == value || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(part -> !part.isEmpty())
                .map(this::parsePositiveLong).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 校验数据范围编号。
     * 只采纳可解析的正整数，避免无效编号参与过滤。
     */
    private Long parsePositiveLong(String value) {
        try {
            long identifier = Long.parseLong(value);
            return identifier > 0L ? identifier : null;
        } catch (NumberFormatException exception) {
            log.warn("忽略非法的数据权限组织 ID: {}", value);
            return null;
        }
    }
}

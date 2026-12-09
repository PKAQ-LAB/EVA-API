package org.pkaq.core.auth.adapter.mybatis.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.adapter.mybatis.rbac.entity.SysRoleResource;
import org.pkaq.core.auth.adapter.mybatis.rbac.mapper.SysRoleResourceMapper;
import org.pkaq.core.auth.spi.IResourcePermissionQuery;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.properties.EvaConfig;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.AntPathMatcher;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 角色资源 Redis 缓存服务。
 *
 * @author PKAQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleResourceCacheService implements IResourcePermissionQuery {

    private static final String CACHE_KEY_PREFIX = "eva:security:tenant:";
    private static final String ROLE_RESOURCE_SEGMENT = ":role-resource:";
    private static final String EMPTY_MARKER = "__EMPTY__";

    // 角色与资源授权关系数据访问接口
    private final SysRoleResourceMapper roleResourceMapper;

    // Redis 数据访问模板
    private final RedisTemplate<Object, Object> redisTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 租户认证查询路由服务
    private final ITenantAuthRouter tenantAuthRoutingService;

    // 接口路径匹配器
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    /**
     * standalone 模式启动后预热角色资源；schema 模式按可信租户懒加载。
     * 按有效角色装载对应资源，建立后续接口校验所需的索引。
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional(rollbackFor = Exception.class)
    public void loadAllRoleResources() {
        // 资源权限关闭时跳过角色资源预热
        if (!evaConfig.getResourcePermission().isEnable()) {
            log.info("资源权限未启用，跳过角色资源权限缓存加载");
            return;
        }

        // 分租户部署按需加载，避免跨租户预热
        if (evaConfig.getTenant().isSchemaMode()) {
            log.info("schema 租户模式按租户懒加载角色资源权限缓存");
            return;
        }
        List<Long> activeRoleIds = roleResourceMapper.selectActiveRoleIds();
        rebuildRoleResources(0L, activeRoleIds);
        log.info("角色资源权限缓存预热完成，共 {} 个角色", activeRoleIds.size());
    }

    /**
     * 刷新指定租户、指定角色的资源缓存。
     * 使旧授权失效，按当前角色关系重新生成可用资源。
     *
     * @param tenantId 租户ID
     * @param roleId 角色ID
     */
    public void refreshRoleCache(Long tenantId, Long roleId) {
        // 缺少角色编号时跳过缓存刷新
        if (roleId == null) {
            return;
        }
        long trustedTenantId = trustedTenantId(tenantId);
        String key = cacheKey(trustedTenantId, roleId);
        List<SysRoleResource> resources = tenantAuthRoutingService.execute(
                trustedTenantId, () -> roleResourceMapper.selectByRoleId(roleId));
        redisTemplate.delete(key);
        Object[] values = resources.stream()
                .map(this::toCacheValue)
                .filter(value -> value != null)
                .toArray();

        // 为空授权写入占位标记，避免重复查询数据库
        if (values.length == 0) {
            redisTemplate.opsForSet().add(key, EMPTY_MARKER);
            return;
        }
        redisTemplate.opsForSet().add(key, values);
    }

    /**
     * 重建指定租户、指定角色的扁平资源表并刷新缓存。
     * 读取有效授权并转换为缓存中用于请求匹配的条目。
     *
     * @param tenantId 租户ID
     * @param roleId 角色ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void rebuildRoleResource(Long tenantId, Long roleId) {
        // 缺少角色编号时跳过缓存刷新
        if (roleId == null) {
            return;
        }
        long trustedTenantId = trustedTenantId(tenantId);
        tenantAuthRoutingService.execute(trustedTenantId, () -> {
            List<SysRoleResource> resources = roleResourceMapper.selectEffectiveResourcesByRoleId(roleId);
            roleResourceMapper.delete(new LambdaQueryWrapper<SysRoleResource>()
                    .eq(SysRoleResource::getRoleId, roleId));

            // 逐条重建角色已授权的请求规则
            for (SysRoleResource resource : resources) {
                resource.setId(null);
                roleResourceMapper.insert(resource);
            }
            return null;
        });
        refreshRoleCache(trustedTenantId, roleId);
    }

    /**
     * 批量重建指定租户的角色资源。
     * 逐个重建角色的资源快照，使授权调整及时生效。
     *
     * @param tenantId 租户ID
     * @param roleIds 角色ID集合
     */
    public void rebuildRoleResources(Long tenantId, Collection<Long> roleIds) {
        // 没有受影响的角色时无需批量重建
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }

        // 分别刷新每个受影响角色的资源缓存
        for (Long roleId : roleIds) {
            rebuildRoleResource(tenantId, roleId);
        }
    }

    /**
     * 检查用户是否拥有访问指定资源的权限。
     * 将用户有效角色对应的授权与请求方法及路径比对。
     *
     * @param tenantId 租户ID
     * @param roleIds 用户角色ID列表
     * @param httpMethod HTTP方法
     * @param requestPath 请求路径
     * @return 是否允许访问
     */
    public boolean hasPermission(Long tenantId, List<Long> roleIds, String httpMethod, String requestPath) {
        // 无角色的身份无法取得资源授权
        if (roleIds == null || roleIds.isEmpty()) {
            return false;
        }
        long trustedTenantId = trustedTenantId(tenantId);

        // 按用户持有的角色依次核验资源授权
        for (Long roleId : roleIds) {
            Set<Object> resources = getOrLoadRoleResources(trustedTenantId, roleId);

            // 逐条比对角色授权的请求方法与路径
            for (Object resource : resources) {
                // 任一已授权规则匹配请求即可放行
                if (matchesResource(String.valueOf(resource), httpMethod, requestPath)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 获取缓存中指定租户、指定角色的全部资源。
     * 依据当前租户和角色定位权限缓存。
     *
     * @param tenantId 租户ID
     * @param roleId 角色ID
     * @return 资源集合
     */
    public Set<Object> getRoleResources(Long tenantId, Long roleId) {
        Set<Object> members = redisTemplate.opsForSet().members(cacheKey(tenantId, roleId));
        return members == null ? Collections.emptySet() : members;
    }

    /**
     * 获取可用于鉴权的角色资源。
     * 优先读取缓存，缺失时再从有效授权关系加载。
     */
    private Set<Object> getOrLoadRoleResources(long tenantId, Long roleId) {
        String key = cacheKey(tenantId, roleId);
        Boolean initialized = redisTemplate.hasKey(key);

        // 缓存尚未初始化时从当前租户加载角色授权
        if (!Boolean.TRUE.equals(initialized)) {
            refreshRoleCache(tenantId, roleId);
        }
        return getRoleResources(tenantId, roleId);
    }

    /**
     * 判断单项授权是否覆盖请求。
     * 同时核对 HTTP 方法和资源路径，避免同路径不同操作混用。
     */
    private boolean matchesResource(String entry, String httpMethod, String requestPath) {
        // 空授权占位符不能参与路径匹配
        if (EMPTY_MARKER.equals(entry)) {
            return false;
        }
        int separatorIndex = entry.indexOf(':');

        // 忽略缺少方法与路径分隔符的缓存项
        if (separatorIndex < 0) {
            return false;
        }
        String method = entry.substring(0, separatorIndex);
        String pattern = entry.substring(separatorIndex + 1);

        // 限定请求方法的资源必须与实际方法一致
        if (!"*".equals(method) && !method.equalsIgnoreCase(httpMethod)) {
            return false;
        }
        return matchesPath(method, pattern, requestPath);
    }

    /**
     * 整理资源匹配信息。
     * 提取请求方法及路径等权限判断所需字段。
     */
    private String toCacheValue(SysRoleResource resource) {
        // 忽略缺少有效路径的资源配置
        if (resource == null || resource.getResourcePath() == null || resource.getResourcePath().isBlank()) {
            return null;
        }
        String method = resource.getHttpMethod();

        // 未限定请求方法时按通配方法缓存
        if (method == null || method.isBlank()) {
            method = "*";
        }
        return method.trim().toUpperCase() + ":" + resource.getResourcePath().trim();
    }

    /**
     * 核对请求路径。
     * 用资源定义中的路径规则匹配本次请求地址。
     */
    private boolean matchesPath(String method, String pattern, String requestPath) {
        // 优先按路径规则完整匹配请求
        if (pathMatcher.match(pattern, requestPath)) {
            return true;
        }

        // 仅允许非根路径的通配方法规则继续匹配下级路径
        if (!"*".equals(method) || "/".equals(pattern)) {
            return false;
        }
        String normalizedPattern = pattern.endsWith("/")
                ? pattern.substring(0, pattern.length() - 1)
                : pattern;
        return requestPath.startsWith(normalizedPattern + "/");
    }

    /**
     * 生成角色资源缓存键。
     * 组合租户和角色标识，防止不同租户的同号角色互相污染。
     */
    private String cacheKey(Long tenantId, Long roleId) {
        return CACHE_KEY_PREFIX + trustedTenantId(tenantId) + ROLE_RESOURCE_SEGMENT + roleId;
    }

    /**
     * 取得可信的权限缓存归属。
     * 从服务端租户上下文确定授权数据的命名空间。
     */
    private long trustedTenantId(Long tenantId) {
        return tenantId == null ? 0L : tenantId;
    }
}

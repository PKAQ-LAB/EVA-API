package org.pkaq.eva.auth.authorization.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.spi.IResourcePermissionQuery;
import org.springframework.stereotype.Service;
import org.springframework.util.AntPathMatcher;

/**
 * 请求资源权限判定，与身份认证和数据范围组装分离。
 *
 * @author PKAQ
 * @date 2026-10-07
 */
@Service
@RequiredArgsConstructor
public class ResourceAuthorizationService {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 角色资源授权缓存服务
    private final IResourcePermissionQuery roleResourceCacheService;

    // 接口路径匹配器
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    /**
     * 判断已认证用户是否允许访问资源。
     * 跳过未开启的资源校验及放行路径，其余按角色和接口比对。
     *
     * @param tenantId 租户编号
     * @param roleIds 可信角色编号
     * @param method 请求方法
     * @param path 请求路径
     * @return 是否允许
     */
    public boolean hasPermission(long tenantId, List<Long> roleIds, String method, String path) {
        // 资源鉴权关闭或命中放行路径时直接通过
        if (!evaConfig.getResourcePermission().isEnable() || isPermitPath(path)) {
            return true;
        }
        return null != roleIds && !roleIds.isEmpty()
                && roleResourceCacheService.hasPermission(tenantId, roleIds, method, path);
    }

    /**
     * 判断接口是否公开。
     * 用配置中的放行规则匹配当前请求地址。
     */
    private boolean isPermitPath(String path) {
        String[] paths = evaConfig.getAuth().getPermit();

        // 未配置放行路径时保持鉴权
        if (null == paths) {
            return false;
        }

        // 逐项匹配免资源鉴权的路径规则
        for (String pattern : paths) {
            // 请求路径命中放行规则时结束检查
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }
}

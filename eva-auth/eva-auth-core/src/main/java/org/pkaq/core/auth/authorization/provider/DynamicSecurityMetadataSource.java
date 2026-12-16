package org.pkaq.core.auth.authorization.provider;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.spi.IRoleResourceQuery;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UrlPathHelper;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 动态URL权限管理器（Spring Security 7.x）
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.resource-permission", name = "enable", havingValue = "true")
public class DynamicSecurityMetadataSource implements AuthorizationManager<RequestAuthorizationContext> {

    // 角色权限查询服务
    private final IRoleResourceQuery rolePermissionService;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 角色 -> 可访问URL集合(严格模式)
    private final Map<String, Set<String>> rolePermMap = new ConcurrentHashMap<>();

    // 可访问URL集合(简化模式)
    private final Set<String> pathPermSet = ConcurrentHashMap.newKeySet();

    // 请求路径解析工具
    private final UrlPathHelper urlPathHelper = new UrlPathHelper();

    /**
     * 初始化资源权限。
     * 资源权限开启时读取角色路径对应关系。
     */
    public void loadResources() {
        // 资源权限关闭时无需加载动态授权规则
        if (!evaConfig.getResourcePermission().isEnable()) {
            return;
        }

        List<Map<String, String>> menusUrl = rolePermissionService.listRoleNamesWithPath();

        // 严格模式下按菜单路径建立授权映射
        if (evaConfig.getResourcePermission().isStrict()) {
            menusUrl.forEach(item -> {
                String roleCode = item.get("code");
                String path = buildFullPath(item);
                rolePermMap.computeIfAbsent(roleCode, k -> new HashSet<>()).add(path);
            });
        } else {
            menusUrl.forEach(item -> {
                String path = buildFullPath(item);
                pathPermSet.add(path);
            });
        }
    }

    /**
     * 还原授权接口地址。
     * 结合模块路径与资源地址确定匹配路径。
     */
    private String buildFullPath(Map<String, String> item) {
        String path = item.get("path");
        String resourcePath = item.get("resource_url");

        // 拼接模块路径前规范化非空资源路径
        if (resourcePath != null && !resourcePath.isBlank()) {
            resourcePath = resourcePath.startsWith("/") ? resourcePath.substring(1) : resourcePath;
        }

        path = path.endsWith("/") ? path + resourcePath : path + "/" + resourcePath;
        return path;
    }

    /**
     * 判定当前请求是否允许访问。
     * 核对认证主体所具权限和目标资源要求。
     */
    @Override
    public AuthorizationDecision authorize(Supplier<? extends Authentication> authenticationSupplier,
                                           RequestAuthorizationContext requestContext) {

        try {
            Authentication authentication = authenticationSupplier.get();
            Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();

            HttpServletRequest request = requestContext.getRequest();
            String requestUrl = urlPathHelper.getPathWithinApplication(request);

            log.info("权限决策：请求地址 [{}]，用户权限[{}]", requestUrl, authorities);

            // 预检请求直接放行
            if (HttpMethod.OPTIONS.matches(request.getMethod())) {
                return new AuthorizationDecision(true);
            }

            // 严格模式：根据用户角色匹配URL
            if (evaConfig.getResourcePermission().isStrict()) {
                String[] userRoles = ThreadUserHelper.getUserRoles();

                // 严格模式拒绝没有角色的身份
                if (userRoles == null || userRoles.length == 0) {
                    return new AuthorizationDecision(false);
                }

                boolean granted = Arrays.stream(userRoles)
                        .anyMatch(role -> {
                            Set<String> urls = rolePermMap.get(role);
                            return urls != null && urls.contains(requestUrl);
                        });

                return new AuthorizationDecision(granted);

            } else { // 简化模式：判断URL是否在pathPermSet
                // 严格模式拒绝没有匹配授权的路径
                if (pathPermSet.isEmpty()) {
                    return new AuthorizationDecision(false);
                }
                boolean granted = pathPermSet.contains(requestUrl);
                return new AuthorizationDecision(granted);
            }

        } catch (Exception ex) {
            log.error("权限决策异常", ex);
            return new AuthorizationDecision(false);
        }
    }

    /**
     * 启动时加载资源。
     * 依赖就绪后装载接口授权规则。
     */
    public void afterPropertiesSet() {
        loadResources();
    }
}

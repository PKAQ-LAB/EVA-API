package org.pkaq.eva.access.properties;

import lombok.Data;

/**
 * 共享访问策略，供租户、资源和数据权限判断使用。
 */
@Data
public class AccessPolicy {
    // 认证能力总开关，设备会话和OpenAPI仍保留各自的机制开关。
    private Authentication authentication = new Authentication();

    // 无需资源鉴权的路径
    private String[] permit;

    /**
     * 获取认证能力配置。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     *
     * @return 认证能力配置
     */
    public Authentication getAuthentication() {
        return null == authentication ? new Authentication() : authentication;
    }

    /**
     * 判断是否启用身份认证能力。
     * 从认证配置读取总开关，供各访问通道使用。
     *
     * @return 是否启用认证
     */
    public boolean isAuthenticationEnabled() {
        return getAuthentication().isEnabled();
    }

    /**
     * 认证能力总开关配置。
     *
     * @author PKAQ
     * @date 2026-10-07
     */
    @Data
    public static class Authentication {
        // 是否启用身份认证
        private boolean enabled = true;

        // 纯认证应用可单独读取角色，不启用资源授权、数据范围或档案查询
        private boolean loadRoles;
    }
}

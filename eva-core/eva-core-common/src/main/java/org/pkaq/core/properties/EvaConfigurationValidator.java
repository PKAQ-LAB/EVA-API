package org.pkaq.core.properties;

import org.pkaq.core.constant.CommonConstant;

import java.util.Set;

/**
 * EVA 配置语义校验器。
 *
 * @author PKAQ
 */
public final class EvaConfigurationValidator {

    private static final Set<String> SUPPORTED_RUNTIME_MODES = Set.of(
            CommonConstant.MODE_STANDALONE,
            CommonConstant.MODE_SINGLETON,
            CommonConstant.MODE_PLATFORM,
            CommonConstant.MODE_SAAS);
    private static final Set<String> SUPPORTED_TENANT_MODES = Set.of(
            TenantProperties.MODE_STANDALONE,
            TenantProperties.MODE_SCHEMA);

    private EvaConfigurationValidator() {
    }

    /**
     * 校验运行模式、租户模式和需要认证的安全能力。
     *
     * @param config EVA 业务配置
     */
    public static void validate(EvaConfig config) {
        if (null == config) {
            throw new IllegalStateException("EVA 配置不能为空");
        }

        validateMode(config.getMode(), SUPPORTED_RUNTIME_MODES, "eva.mode");
        validateMode(config.getTenant().getMode(), SUPPORTED_TENANT_MODES, "eva.tenant.mode");
        validateSecurityCapabilities(config);
    }

    private static void validateSecurityCapabilities(EvaConfig config) {
        if (config.getAuth().isAuthenticationEnabled()) {
            return;
        }
        if (config.getResourcePermission().isEnable()) {
            throw new IllegalStateException("eva.resource-permission.enable 开启时必须开启认证");
        }
        if (config.getDataPermission().isEnable()) {
            throw new IllegalStateException("eva.data-permission.enable 开启时必须开启认证");
        }
        if (config.getTenant().isEnable()) {
            throw new IllegalStateException("eva.tenant.enable 开启时必须开启认证");
        }
    }

    private static void validateMode(String mode, Set<String> supportedModes, String propertyName) {
        if (null == mode || supportedModes.stream().noneMatch(item -> item.equalsIgnoreCase(mode))) {
            throw new IllegalStateException(propertyName + " 配置值不受支持: " + mode);
        }
    }
}

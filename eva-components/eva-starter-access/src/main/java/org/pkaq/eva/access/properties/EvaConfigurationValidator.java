package org.pkaq.eva.access.properties;

import java.util.Set;
import org.pkaq.eva.access.constant.AccessConstants;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * EVA 配置语义校验器。
 *
 * @author PKAQ
 */
public final class EvaConfigurationValidator implements SmartInitializingSingleton {

    private static final Set<String> SUPPORTED_RUNTIME_MODES = Set.of(
            AccessConstants.MODE_STANDALONE,
            AccessConstants.MODE_SINGLETON,
            AccessConstants.MODE_PLATFORM,
            AccessConstants.MODE_SAAS);
    private static final Set<String> SUPPORTED_TENANT_MODES = Set.of(
            TenantProperties.MODE_STANDALONE,
            TenantProperties.MODE_SCHEMA);

    // 使用宿主实际注入的配置，包括自定义配置与认证扩展
    private final EvaConfig config;

    /**
     * 接收实际生效的访问策略。
     * 由共享配置和认证配置导入同一个校验器。
     */
    public EvaConfigurationValidator(EvaConfig config) {
        this.config = config;
    }

    /**
     * 绑定完成后校验访问策略。
     * 部署模式无效或匿名访问与权限开关冲突时阻止启动。
     */
    @Override
    public void afterSingletonsInstantiated() {
        validate(config);
    }

    /**
     * 校验运行模式、租户模式和需要认证的安全能力。
     * 检查运行方式和认证依赖，避免带着矛盾的安全配置启动。
     *
     * @param config EVA 业务配置
     */
    public static void validate(EvaConfig config) {
        // 启动前必须取得完整的 EVA 配置
        if (null == config) {
            throw new IllegalStateException("EVA 配置不能为空");
        }

        validateMode(config.getMode(), SUPPORTED_RUNTIME_MODES, "eva.mode");
        validateMode(config.getTenant().getMode(), SUPPORTED_TENANT_MODES, "eva.tenant.mode");
        validateSecurityCapabilities(config);
    }

    /**
     * 校验安全能力集合。
     * 核对认证开关与依赖登录身份的安全能力能否同时成立。
     */
    private static void validateSecurityCapabilities(EvaConfig config) {
        // 已经启用身份认证时无需检查匿名模式的限制
        if (config.getAuth().isAuthenticationEnabled()) {
            return;
        }

        // 资源授权需要先确定登录身份
        if (config.getResourcePermission().isEnable()) {
            throw new IllegalStateException("eva.resource-permission.enable 开启时必须开启认证");
        }

        // 数据范围过滤依赖可信的用户身份
        if (config.getDataPermission().isEnable()) {
            throw new IllegalStateException("eva.data-permission.enable 开启时必须开启认证");
        }

        // 租户隔离依赖可验证的登录上下文
        if (config.getTenant().isEnable()) {
            throw new IllegalStateException("eva.tenant.enable 开启时必须开启认证");
        }
    }

    /**
     * 校验模式。
     * 对照受支持的取值集合拦截缺失或未知模式。
     */
    private static void validateMode(String mode, Set<String> supportedModes, String propertyName) {
        // 启动时拒绝缺失或不受支持的运行模式
        if (null == mode || supportedModes.stream().noneMatch(item -> item.equalsIgnoreCase(mode))) {
            throw new IllegalStateException(propertyName + " 配置值不受支持: " + mode);
        }
    }
}

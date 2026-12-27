package org.pkaq.eva.access.properties;

import lombok.Getter;
import lombok.Setter;
import org.pkaq.eva.access.constant.AccessConstants;

/**
 * 绑定执行身份、租户和权限策略，供无 Web 的数据处理任务及认证应用共同使用。
 */
@Getter
@Setter
public class EvaConfig {
    // 运行模式：standalone=非租户系统，platform=平台管理端，saas=租户端
    private String mode = AccessConstants.MODE_STANDALONE;

    // 多租户模式专属配置
    private TenantProperties tenant = new TenantProperties();

    // 数据权限配置
    private DataPermission dataPermission = new DataPermission();

    // 资源权限配置
    private ResourcePermission resourcePermission = new ResourcePermission();

    // 未安装认证组件时只绑定共享访问策略
    private final AccessPolicy auth;

    /**
     * 创建独立访问策略。
     * 无需加载认证实现即可使用租户与权限配置。
     */
    public EvaConfig() {
        this(new AccessPolicy());
    }

    /**
     * 指定当前应用的访问策略。
     * 认证组件使用扩展类型绑定同一份认证开关和放行路径。
     */
    protected EvaConfig(AccessPolicy auth) {
        this.auth = auth;
    }

    /**
     * 读取数据权限。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public DataPermission getDataPermission() {
        return null == this.dataPermission ? new DataPermission() : dataPermission;
    }

    /**
     * 读取资源权限。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public ResourcePermission getResourcePermission() {
        return null == resourcePermission ? new ResourcePermission() : resourcePermission;
    }

    /**
     * 读取租户。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public TenantProperties getTenant() {
        return null == tenant ? new TenantProperties() : tenant;
    }

    /**
     * 判断当前是否运行在单体模式。
     * 结合租户开关与运行方式识别单体部署。
     */
    public boolean isStandaloneMode() {
        return AccessConstants.MODE_STANDALONE.equalsIgnoreCase(mode)
                || AccessConstants.MODE_SINGLETON.equalsIgnoreCase(mode);
    }

    /**
     * 判断是否为平台模式。
     * 忽略大小写比较当前模式与平台模式标识。
     */
    public boolean isPlatformMode() {
        return AccessConstants.MODE_PLATFORM.equalsIgnoreCase(mode);
    }

    /**
     * 判断是否为 SaaS 模式。
     * 忽略大小写比较当前模式与 SaaS 模式标识。
     */
    public boolean isSaasMode() {
        return AccessConstants.MODE_SAAS.equalsIgnoreCase(mode);
    }
}

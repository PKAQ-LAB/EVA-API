package org.pkaq.core.properties;

import lombok.Data;
import org.pkaq.core.constant.CommonConstant;

import java.time.Duration;

/**
 * 业务配置读取类
 *
 * @author PKAQ
 */
@Data
public class EvaConfig {
    // 运行模式：standalone=非租户系统，platform=平台管理端，saas=租户端
    private String mode = CommonConstant.MODE_STANDALONE;

    // 微服务访问配置
    private Cloud cloud = new Cloud();

    // 客户端信息采集配置
    private ClientInfoProperties clientInfo = new ClientInfoProperties();

    // 多租户模式专属配置
    private TenantProperties tenant = new TenantProperties();

    // 是否开启国际化
    private boolean i18n;

    // 是否启用重复提交判断
    private boolean norepeatCheck;

    // 重复提交锁定时间
    private Duration norepeatTtl = Duration.ofSeconds(1);

    // 业务日志配置
    private BizLog bizlog = new BizLog();

    // 分页配置
    private Page page = new Page();

    // 文件上传配置
    private File upload = new File();

    // cookie 配置
    private Cookie cookie = new Cookie();

    // 鉴权配置
    private Auth auth = new Auth();

    // 数据权限配置
    private DataPermission dataPermission = new DataPermission();

    // 资源权限配置
    private ResourcePermission resourcePermission = new ResourcePermission();

    // 是否启用license 授权机制
    private License license = new License();

    // 缓存配置
    private Cache cache = new Cache();

    /**
     * 获取业务日志配置。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public BizLog getBizlog() {
        return null == this.bizlog ? new BizLog() : bizlog;
    }

    /**
     * 读取上传。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public File getUpload() {
        return null == this.upload ? new File() : upload;
    }



    /**
     * 读取Cookie。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Cookie getCookie() {
        return null == this.cookie ? new Cookie() : cookie;
    }

    /**
     * 读取认证。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Auth getAuth() {
        return null == this.auth ? new Auth() : auth;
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
     * 读取许可证。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public License getLicense() {
        return null == license ? new License() : license;
    }

    /**
     * 读取缓存。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Cache getCache() {
        return null == cache ? new Cache() : cache;
    }

    /**
     * 读取租户。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public TenantProperties getTenant() {
        return null == tenant ? new TenantProperties() : tenant;
    }

    /**
     * 读取云。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public Cloud getCloud() {
        return null == cloud ? new Cloud() : cloud;
    }

    /**
     * 读取客户端信息。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public ClientInfoProperties getClientInfo() {
        return null == clientInfo ? new ClientInfoProperties() : clientInfo;
    }

    /**
     * 判断当前是否运行在单体模式。
     * 结合租户开关与运行方式识别单体部署。
     */
    public boolean isStandaloneMode() {
        return CommonConstant.MODE_STANDALONE.equalsIgnoreCase(mode)
                || CommonConstant.MODE_SINGLETON.equalsIgnoreCase(mode);
    }

    /**
     * 判断是否为平台模式。
     * 忽略大小写比较当前模式与平台模式标识。
     */
    public boolean isPlatformMode() {
        return CommonConstant.MODE_PLATFORM.equalsIgnoreCase(mode);
    }

    /**
     * 判断是否为 SaaS 模式。
     * 忽略大小写比较当前模式与 SaaS 模式标识。
     */
    public boolean isSaasMode() {
        return CommonConstant.MODE_SAAS.equalsIgnoreCase(mode);
    }
}

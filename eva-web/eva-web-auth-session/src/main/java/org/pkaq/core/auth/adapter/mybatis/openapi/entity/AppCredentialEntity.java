package org.pkaq.core.auth.adapter.mybatis.openapi.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.core.mybatis.mvc.entity.StdEntity;

import java.time.LocalDateTime;

/**
 * OpenAPI应用凭证实体
 *
 * @author PKAQ
 */
@Data
@Alias("openApiAppCredential")
@TableName("api_app_credential")
@EqualsAndHashCode(callSuper = true)
public class AppCredentialEntity extends StdEntity {

    // AppKey(唯一标识)
    @TableField("app_key")
    private String appKey;

    // AppSecret(BCrypt加密存储)
    @TableField("app_secret")
    private String appSecret;

    // 应用名称
    @TableField("app_name")
    private String appName;

    // 状态 1-启用, 0-禁用
    @TableField("status")
    private Integer status;

    // QPS限制
    @TableField("rate_limit")
    private Integer rateLimit;

    /**
     * API权限列表(JSON格式)
     * 例如: "*" 表示全部权限
     * 例如: "/api/v1/user/*,/api/v1/data/*" 表示特定路径
     */

    // 应用获准调用的接口范围
    @TableField("api_permissions")
    private String apiPermissions;

    // 过期时间
    @TableField("expire_time")
    private LocalDateTime expireTime;

    // IP白名单(逗号分隔)
    @TableField("ip_whitelist")
    private String ipWhitelist;

    /**
     * 检查AppKey是否有效
     * 结合可用状态和有效期限拒绝失效凭据。
     *
     * @return true-有效, false-无效
     */
    public boolean isValid() {
        // 未启用的应用凭据不能用于认证
        if (status == null || status != 1) {
            return false;
        }

        // 超过截止时间的应用凭据立即失效
        if (expireTime != null && LocalDateTime.now().isAfter(expireTime)) {
            return false;
        }

        return true;
    }

    /**
     * 检查是否有API访问权限
     * 将请求接口与该凭据允许访问的接口范围比对。
     *
     * @param apiPath API路径
     * @return true-有权限, false-无权限
     */
    public boolean hasApiPermission(String apiPath) {
        // 未配置接口范围时沿用全部接口可用的约定
        if (apiPermissions == null || apiPermissions.isEmpty()) {
            return true;
        }

        // 通配授权允许访问所有接口
        if ("*".equals(apiPermissions.trim())) {
            return true;
        }

        String[] permissions = apiPermissions.split(",");

        // 逐项匹配凭据允许访问的接口路径
        for (String permission : permissions) {
            String trimmed = permission.trim();

            // 完整路径一致时直接允许访问
            if (trimmed.equals(apiPath)) {
                return true;
            }

            // 仅对带目录通配符的规则执行前缀匹配
            if (trimmed.endsWith("/*")) {
                String prefix = trimmed.substring(0, trimmed.length() - 2);

                // 请求落在已授权目录内时允许访问
                if (apiPath.startsWith(prefix)) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * 检查IP是否在白名单内
     * 按应用配置的地址限制判断当前客户端能否访问。
     *
     * @param clientIp 客户端IP
     * @return true-在白名单, false-不在白名单
     */
    public boolean isIpAllowed(String clientIp) {
        // 未配置地址白名单时不限制调用来源
        if (ipWhitelist == null || ipWhitelist.isEmpty()) {
            return true;
        }

        String[] allowedIps = ipWhitelist.split(",");

        // 逐项核对调用方是否在地址白名单内
        for (String ip : allowedIps) {
            // 去掉配置空格后精确匹配客户端地址
            if (ip.trim().equals(clientIp)) {
                return true;
            }
        }

        return false;
    }
}

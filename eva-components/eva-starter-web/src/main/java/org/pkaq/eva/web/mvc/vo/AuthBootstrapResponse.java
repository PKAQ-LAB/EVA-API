package org.pkaq.eva.web.mvc.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import org.pkaq.eva.core.mvc.vo.Response;

/**
 * 仅用于登录和菜单初始化成功响应的当前资源及数据权限能力快照。
 *
 * @param <T> 保持原结构的响应数据
 * @author PKAQ
 * @date 2026-10-28
 */
public final class AuthBootstrapResponse<T> extends Response<T> {
    // 是否启用资源权限校验
    @Getter
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final boolean resourcePermissionEnabled;

    // 是否启用数据权限过滤
    @Getter
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private final boolean dataPermissionEnabled;

    /**
     * 初始化认证启动响应。
     * 通过构造参数设置resourcePermissionEnabled、dataPermissionEnabled，供实例后续使用。
     */
    private AuthBootstrapResponse(boolean resourcePermissionEnabled, boolean dataPermissionEnabled) {
        this.resourcePermissionEnabled = resourcePermissionEnabled;
        this.dataPermissionEnabled = dataPermissionEnabled;
    }

    /**
     * 保留原成功响应的业务状态、国际化参数和数据，仅补充当前绑定能力。
     * 从成功的认证结果复制业务数据并补充权限开关。
     *
     * @param original 原成功响应
     * @param resourcePermissionEnabled 当前配置bean的资源权限开关
     * @param dataPermissionEnabled 当前配置bean的数据权限开关
     * @param <T> 原响应数据类型
     * @return 携带能力快照的认证成功响应
     */
    public static <T> AuthBootstrapResponse<T> fromSuccess(Response<T> original, boolean resourcePermissionEnabled,
                                                         boolean dataPermissionEnabled) {
        // 只有已认证成功的结果才能附加权限开关
        if (null == original || !original.isSuccess()) {
            throw new IllegalArgumentException("仅成功认证响应可提供资源权限能力");
        }
        AuthBootstrapResponse<T> response = new AuthBootstrapResponse<>(resourcePermissionEnabled,
                dataPermissionEnabled);
        response.setSuccess(original.isSuccess());
        response.setCode(original.getCode());
        response.setMessage(original.getMessage());
        response.setMtype(original.getMtype());
        response.setArgs(original.getArgs());
        response.setData(original.getData());
        return response;
    }
}

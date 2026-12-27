package org.pkaq.eva.auth.session.authentication.domain;

import lombok.EqualsAndHashCode;
import org.pkaq.eva.auth.authentication.domain.GrantedRoles;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.util.Assert;

/**
 * 自定义 spring 权限对象
 */
@EqualsAndHashCode
public final class AccountGrantedAuthority implements GrantedAuthority {

    // 认证授权使用的角色标识
    private final String role;

    // 认证用户获授的角色详情
    private GrantedRoles roleEntity;

    /**
     * 封装认证角色。
     * 保存角色快照，供安全框架读取权限标识。
     */
    public AccountGrantedAuthority(String role) {
        Assert.hasText(role, "A granted authority textual representation is required");
        this.role = role;
    }

    /**
     * 封装认证角色。
     * 保存角色快照，供安全框架读取权限标识。
     */
    public AccountGrantedAuthority(String role, GrantedRoles roleEntity) {
        Assert.hasText(role, "A granted authority textual representation is required");
        Assert.notNull(roleEntity, "A granted authority textual representation is required");
        this.role = role;
        this.roleEntity = roleEntity;
    }

    /**
     * 返回框架识别的角色权限。
     * 从当前角色提取用于访问决策的权限名称。
     */
    @Override
    public String getAuthority() {
        return this.role;
    }

    /**
     * 取得授权依据。
     * 向需要角色详细资料的调用方返回对应角色快照。
     */
    public GrantedRoles getRoleEntity() {
        return this.roleEntity;
    }

}

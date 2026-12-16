package org.pkaq.core.auth.authentication.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.ToString;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * JWT用户详情
 *
 * @author PKAQ
 */
@Data
public class JwtUserDetail implements UserDetails {
    /**
     * 用户ID
     */
    private final Long id;
    /**
     * 用户账号
     */
    private final String account;
    /**
     * 租户ID
     */
    private final Long tenantId;
    /**
     * 密码
     */
    @JsonIgnore
    @ToString.Exclude
    private final String password;
    /**
     * 权限集合
     */
    private final Collection<? extends GrantedAuthority> authorities;
    /**
     * 是否未锁定
     */
    @JsonIgnore
    private boolean accountNonLocked;
    /**
     * 部门ID
     */
    private Long deptId;
    /**
     * 部门名称
     */
    private String deptName;
    /**
     * 用户姓名
     */
    private String name;

    // 登录审计只取档案姓名，不能使用昵称或账号补位。
    @JsonIgnore
    @ToString.Exclude
    private String profileName;

    /**
     * 用户昵称
     */
    private String nickName;
    /**
     * 角色ID列表（写入JWT）
     */
    @JsonIgnore
    private List<Long> roleIds;
    /**
     * 权限版本号（写入JWT）
     */
    @JsonIgnore
    private Long permVer;

    public JwtUserDetail(Long id,
                         String account,
                         Long tenantId,
                         String password,
                         Long deptId,
                         String name,
                         String nickName,
                         boolean accountNonLocked,
                         Collection<? extends GrantedAuthority> authorities) {
        this.id = id;
        this.account = account;
        this.tenantId = tenantId;
        this.password = password;
        this.deptId = deptId;
        this.name = name;
        this.nickName = nickName;
        this.accountNonLocked = !accountNonLocked;
        this.authorities = authorities;
    }

    @Override
    public String getUsername() {
        return this.account;
    }

    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @JsonIgnore
    @Override
    public boolean isEnabled() {
        return true;
    }
}

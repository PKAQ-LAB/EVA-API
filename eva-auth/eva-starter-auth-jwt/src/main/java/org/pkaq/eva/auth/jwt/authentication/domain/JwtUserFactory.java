package org.pkaq.eva.auth.jwt.authentication.domain;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.pkaq.eva.auth.authentication.domain.GrantedRoles;
import org.pkaq.eva.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.eva.auth.spi.model.AccountSnapshot;
import org.pkaq.eva.auth.spi.model.RoleSnapshot;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.springframework.beans.BeanUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * JwtUser 工厂
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public final class JwtUserFactory {

    /**
     * 限制用户身份工厂实例化。
     * 统一通过工厂方法组装安全框架所需的认证主体。
     */
    private JwtUserFactory() {
    }

    /**
     * 组合账号凭据与可选管理资料，不要求资料存在。
     * 将账号状态、用户档案及角色快照合并成认证主体。
     * @param user 账号快照
     * @param roles 权限快照
     * @param profile 可选管理资料
     * @return 登录身份
     */
    public static JwtUserDetail create(AccountSnapshot user, List<RoleSnapshot> roles, AccountProfileSnapshot profile) {
        String profileName = null != profile && StringUtils.hasText(profile.getName()) ? profile.getName() : null;
        var detail = new JwtUserDetail(
                user.getId(),
                user.getAccount(),
                user.getTenantId(),
                user.getPassword(),
                null == profile ? null : profile.getDeptId(),
                null != profileName ? profileName
                        : StringUtils.hasText(user.getNickName()) ? user.getNickName() : user.getAccount(),
                user.getNickName(),
                FrozenEnumm.FROZEN == user.getFrozen(),
                CollectionUtils.isEmpty(roles) ? Collections.emptyList() : mapToGrantedAuthorities(roles));

        // 设置角色ID列表和权限版本号（用于写入JWT）
        if (!CollectionUtils.isEmpty(roles)) {
            detail.setRoleIds(roles.stream().map(RoleSnapshot::getId).toList());
        }
        detail.setProfileName(profileName);
        detail.setPermVer(user.getPermVer() != null ? user.getPermVer() : 0L);

        return detail;
    }

    /**
     * 转换登录角色。
     * 把业务角色集合映射为安全框架可识别的授权项。
     */
    private static List<JwtGrantedAuthority> mapToGrantedAuthorities(List<RoleSnapshot> authorities) {
        return authorities.stream()
                .map(item -> {
                    GrantedRoles grantedRoles = new GrantedRoles();
                    BeanUtils.copyProperties(item, grantedRoles);
                    return new JwtGrantedAuthority(item.getCode(), grantedRoles);
                })
                .collect(Collectors.toList());
    }
}

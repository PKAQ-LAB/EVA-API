package org.pkaq.core.auth.authentication.domain;

import org.pkaq.core.auth.spi.model.RoleSnapshot;
import org.pkaq.core.auth.spi.model.AccountSnapshot;
import org.pkaq.core.auth.spi.model.AccountProfileSnapshot;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.util.BeanUtils;
import org.pkaq.core.util.CollUtils;
import org.pkaq.core.util.StrUtils;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * JwtUser 工厂
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public final class JwtUserFactory {

    private JwtUserFactory() {
    }

    /**
     * 组合账号凭据与可选管理资料，不要求资料存在。
     * @param user 账号快照
     * @param roles 权限快照
     * @param profile 可选管理资料
     * @return 登录身份
     */
    public static JwtUserDetail create(AccountSnapshot user, List<RoleSnapshot> roles, AccountProfileSnapshot profile) {
        String profileName = null != profile && StrUtils.isNotBlank(profile.getName()) ? profile.getName() : null;
        var detail = new JwtUserDetail(
                user.getId(),
                user.getAccount(),
                user.getTenantId(),
                user.getPassword(),
                null == profile ? null : profile.getDeptId(),
                null != profileName ? profileName
                        : StrUtils.isNotBlank(user.getNickName()) ? user.getNickName() : user.getAccount(),
                user.getNickName(),
                FrozenEnumm.FROZEN == user.getFrozen(),
                CollUtils.isEmpty(roles) ? Collections.emptyList() : mapToGrantedAuthorities(roles));

        // 设置角色ID列表和权限版本号（用于写入JWT）
        if (CollUtils.isNotEmpty(roles)) {
            detail.setRoleIds(roles.stream().map(RoleSnapshot::getId).toList());
        }
        detail.setProfileName(profileName);
        detail.setPermVer(user.getPermVer() != null ? user.getPermVer() : 0L);

        return detail;
    }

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

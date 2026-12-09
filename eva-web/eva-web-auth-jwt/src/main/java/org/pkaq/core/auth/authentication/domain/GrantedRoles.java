package org.pkaq.core.auth.authentication.domain;

import lombok.Data;

/**
 * 表示当前登录身份取得的角色授权信息。
 *
 */
@Data
public class GrantedRoles {
    // 角色名称
    private String name;

    // 角色编码
    private String code;

}

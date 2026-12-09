package org.pkaq.core.auth.authentication.vo;

import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 登录用户信息
 *
 * @author PKAQ
 */
@Data
public class LoginUserInfoVo {
    // 登录账号 ID
    private Long id;

    // 登录账号
    private String account;

    // 登录用户名
    private String username;

    // 所属部门 ID
    private Long deptId;

    // 所属部门名称
    private String deptName;

    // 当前登录用户的显示名称
    private String name;

    // 用户昵称
    private String nickName;

    // 当前用户获授的权限集合
    private List<String> authorities;

    // 当前身份可用的业务能力
    private Set<String> capabilities;
}

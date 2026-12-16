package org.pkaq.core.mybatis.account.entity;

import com.baomidou.mybatisplus.annotation.SqlCondition;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.apache.ibatis.type.Alias;
import org.pkaq.core.mybatis.mvc.entity.StdEntity;

import java.sql.Date;

/**
 * 唯一账号持久化模型，不包含组织和管理档案。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
@Alias("account")
@TableName(value = "SYS_ACCOUNT", excludeProperty = "tenantId")
@EqualsAndHashCode(callSuper = true)
public class AccountEntity extends StdEntity {
    // 登录账号
    private String account;

    // 账号认证口令
    @JsonIgnore
    @ToString.Exclude
    private String password;

    // 头像地址
    private String avatar;

    // 用户昵称
    @TableField(condition = SqlCondition.LIKE)
    private String nickName;

    // 联系电话
    @TableField(condition = SqlCondition.LIKE)
    private String tel;

    // 电子邮箱
    private String email;

    // 上次登录 IP
    private String lastIp;

    // 上次登录时间
    private Date lastLogin;

    // 账号权限版本号
    private Long permVer;
}

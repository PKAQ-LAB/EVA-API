package org.pkaq.eva.account;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.sql.Date;
import lombok.Data;
import lombok.ToString;
import org.pkaq.eva.core.enums.FrozenEnumm;

/**
 * 账号创建参数，密码仅用于校验和单次哈希。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
public class AccountCreationCommand {
    // 登录账号 ID
    private Long id;

    // 登录账号
    private String account;

    // 账号认证口令
    @JsonIgnore
    @ToString.Exclude
    private String password;

    // 头像地址
    private String avatar;

    // 用户昵称
    private String nickName;

    // 联系电话
    private String tel;

    // 电子邮箱
    private String email;

    // 冻结或只读状态
    private FrozenEnumm frozen;

    // 备注
    private String remark;

    // 显示顺序
    private Double sort;

    // 上次登录 IP
    private String lastIp;

    // 上次登录时间
    private Date lastLogin;
}

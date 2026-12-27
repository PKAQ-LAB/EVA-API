package org.pkaq.eva.auth.spi.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Date;
import lombok.Data;
import lombok.ToString;
import org.pkaq.eva.core.enums.FrozenEnumm;

/**
 * 认证使用的只读账号投影，与 ORM 实体及权限集合隔离。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
public class AccountSnapshot {
    // 登录账号 ID
    private Long id;

    // 登录账号
    private String account;

    // 账号认证口令
    @JsonIgnore
    @ToString.Exclude
    private String password;

    // 用户昵称
    private String nickName;

    // 数据所属租户 ID
    private Long tenantId;

    // 账号权限版本号
    private Long permVer;

    // 冻结或只读状态
    private FrozenEnumm frozen;

    // 所属租户冻结状态
    private FrozenEnumm tenantFrozen;

    // 所属租户授权截止时间
    private Date tenantExpirationDate;
}

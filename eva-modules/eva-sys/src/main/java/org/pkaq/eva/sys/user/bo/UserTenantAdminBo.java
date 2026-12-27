package org.pkaq.eva.sys.user.bo;

import lombok.Data;
import org.pkaq.eva.core.mvc.bo.Bo;

/**
 * 租户管理员创建参数。
 *
 * @author PKAQ
 */
@Data
public class UserTenantAdminBo implements Bo {
    // 租户管理员账号 ID
    private Long id;

    // 登录账号
    private String account;

    // 账号认证口令
    private String password;

    // 数据所属租户 ID
    private Long tenantId;
}

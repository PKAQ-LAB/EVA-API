package org.pkaq.core.auth.spi.model;

import lombok.Data;

/**
 * 仅权限应用使用的可选管理资料，不携带凭据。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
public class AccountProfileSnapshot {
    // 关联的账号 ID
    private Long accountId;

    // 用户档案编码
    private String code;

    // 用户档案姓名
    private String name;

    // 所属部门 ID
    private Long deptId;
}

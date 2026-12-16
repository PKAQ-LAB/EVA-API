package org.pkaq.core.auth.spi.model;

import lombok.Data;

/**
 * 权限决策使用的角色快照，不携带持久化行为。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
public class RoleSnapshot {
    // 角色 ID
    private Long id;

    // 角色名称
    private String name;

    // 角色编码
    private String code;

    // 角色数据权限范围编码
    private String dataScope;

    // 指定部门的数据范围 ID 集合
    private String dataOrgIds;

    // 指定岗位的数据准入 ID 集合
    private String dataPostIds;

    // 逻辑删除标记
    private Long deleted;
}

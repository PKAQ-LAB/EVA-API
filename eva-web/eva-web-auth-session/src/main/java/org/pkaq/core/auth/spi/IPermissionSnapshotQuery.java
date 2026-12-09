package org.pkaq.core.auth.spi;

import org.pkaq.core.auth.spi.model.RoleSnapshot;
import java.util.List;

/**
 * 当前账号可信角色与数据范围的查询端口。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
public interface IPermissionSnapshotQuery {
    /**
     * 在当前可信租户上下文内读取权限快照。
     * 读取用户仍然有效的角色及数据范围，供本次请求授权。
     * @param userId 用户编号
     * @return 有效角色列表
     */
    List<RoleSnapshot> findRoles(Long userId);

    /**
     * 当前可信源内有效0006角色与有效岗位的交集，仅供本请求读取资格。
     * 核对当前有效岗位与角色指定岗位，形成可用的读取范围。
     */
    default java.util.Map<Long, List<Long>> findEligiblePostScopes(Long userId) {
        return java.util.Map.of();
    }
}

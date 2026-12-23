package org.pkaq.core.auth.adapter.mybatis.role.service;

import lombok.RequiredArgsConstructor;
import org.pkaq.core.auth.adapter.mybatis.role.entity.AuthRoleEntity;
import org.pkaq.core.auth.adapter.mybatis.role.mapper.AuthRoleMapper;
import org.pkaq.core.auth.spi.IPermissionSnapshotQuery;
import org.pkaq.core.auth.spi.model.RoleSnapshot;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 将持久化角色转换为权限快照的适配器。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Service
@RequiredArgsConstructor
public class MybatisPermissionSnapshotQuery implements IPermissionSnapshotQuery {
    // 角色数据访问接口
    private final AuthRoleMapper roleMapper;

    // 当前用户岗位准入条件查询接口
    private final MybatisPostEligibilityQuery postEligibility;

    /**
     * 查找用户可命中的岗位范围。
     * 核对当前有效岗位与角色指定岗位，形成可用的读取范围。
     */
    @Override
    public java.util.Map<Long, List<Long>> findEligiblePostScopes(Long userId) {
        return postEligibility.find(userId);
    }

    /**
     * 在已绑定的租户上下文中查询有效角色。
     * 读取用户仍然有效的角色及数据范围，供本次请求授权。
     * @param userId 用户编号
     * @return 纯权限快照列表
     */
    @Override
    public List<RoleSnapshot> findRoles(Long userId) {
        List<AuthRoleEntity> roles = roleMapper.selectByUserId(userId);
        return null == roles ? List.of() : roles.stream()
                .filter(AuthRoleEntity::hasValidCode).map(this::toSnapshot).toList();
    }

    /**
     * 生成角色权限快照。
     * 将角色标识、编码和数据范围转换为认证侧对象。
     */
    private RoleSnapshot toSnapshot(AuthRoleEntity role) {
        RoleSnapshot snapshot = new RoleSnapshot();
        snapshot.setId(role.getId());
        snapshot.setCode(role.getCode());
        snapshot.setName(role.getName());
        snapshot.setDataScope(role.getDataScope());
        snapshot.setDataOrgIds(role.getDataOrgIds());
        snapshot.setDataPostIds(role.getDataPostIds());
        snapshot.setDeleted(role.getDeleted());
        return snapshot;
    }
}

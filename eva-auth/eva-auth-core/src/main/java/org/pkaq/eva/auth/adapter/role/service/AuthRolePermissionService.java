package org.pkaq.eva.auth.adapter.role.service;

import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.adapter.role.mapper.AuthRoleResourceMapper;
import org.pkaq.eva.auth.spi.IRoleResourceQuery;
import org.springframework.stereotype.Service;

/**
 * 认证角色资源服务
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class AuthRolePermissionService implements IRoleResourceQuery {

    // 角色与资源授权关系数据访问接口
    private final AuthRoleResourceMapper roleResourceMapper;

    /**
     * 查询角色与资源路径映射
     * 按资源授权关系整理每个接口所需的角色名称。
     *
     * @return 角色编码与路径集合
     */
    public List<Map<String, String>> listRoleNamesWithPath() {
        return roleResourceMapper.listRoleNamesWithPath();
    }
}

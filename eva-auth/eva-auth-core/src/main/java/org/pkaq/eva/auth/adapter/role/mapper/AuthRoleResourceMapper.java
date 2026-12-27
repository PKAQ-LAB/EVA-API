package org.pkaq.eva.auth.adapter.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Repository;

/**
 * 认证角色资源Mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface AuthRoleResourceMapper extends BaseMapper<Object> {
    /**
     * 根据URL返回匹配的权限名称
     * 按资源授权关系整理每个接口所需的角色名称。
     *
     * @return 角色编码与路径列表
     */
    List<Map<String, String>> listRoleNamesWithPath();
}

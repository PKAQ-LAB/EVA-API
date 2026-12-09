package org.pkaq.core.auth.adapter.mybatis.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.pkaq.core.auth.adapter.mybatis.role.entity.AuthRoleEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 认证角色Mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface AuthRoleMapper extends BaseMapper<AuthRoleEntity> {
    /**
     * 根据用户ID查询角色列表
     * 通过用户角色关系取得当前用户的角色集合。
     *
     * @param userId 用户ID
     * @return 角色列表
     */
    List<AuthRoleEntity> selectByUserId(Long userId);
}

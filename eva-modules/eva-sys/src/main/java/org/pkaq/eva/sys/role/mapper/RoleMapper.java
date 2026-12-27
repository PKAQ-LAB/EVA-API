package org.pkaq.eva.sys.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.pkaq.eva.core.annotation.Ignore;
import org.pkaq.eva.sys.role.entity.RoleEntity;
import org.springframework.stereotype.Repository;

/**
 * 角色管理mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface RoleMapper extends BaseMapper<RoleEntity> {
    /**
     * 根据UserID查询角色权限
     * 通过用户角色关系取得当前用户的角色集合。
     *
     * @param userId
     * @return
     */
    @Ignore
    List<RoleEntity> selectByUserId(String userId);
}

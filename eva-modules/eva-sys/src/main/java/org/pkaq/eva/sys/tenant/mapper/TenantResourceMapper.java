package org.pkaq.eva.sys.tenant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.pkaq.eva.sys.tenant.entity.TenantResourceEntity;
import org.springframework.stereotype.Repository;

/**
 * 租户授权资源 Mapper。
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface TenantResourceMapper extends BaseMapper<TenantResourceEntity> {
    /**
     * 取得租户资源上限。
     * 按目标租户汇总平台已授资源编号。
     */
    Set<Long> selectAuthorizedResourceIds(@Param("tenantId") Long tenantId);

    /**
     * 收回超出租户边界的授权。
     * 移除本地角色已不再享有的资源关系。
     */
    int deleteUnauthorizedRoleResources(@Param("tenantId") Long tenantId,
                                        @Param("resourceIds") Set<Long> resourceIds);

    /**
     * 定位租户用户。
     * 收集指定租户的账号编号供权限变更处理。
     */
    Set<Long> selectTenantUserIds(@Param("tenantId") Long tenantId);

    /**
     * 定位租户角色。
     * 读取目标租户的角色编号供资源同步。
     */
    Set<Long> selectTenantRoleIds(@Param("tenantId") Long tenantId);
}

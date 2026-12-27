package org.pkaq.eva.sys.tenant.pkg.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.pkaq.eva.sys.tenant.pkg.entity.TenantPackageResourceEntity;

/**
 * 租户套餐授权资源 Mapper。
 *
 * @author PKAQ
 */
@Mapper
public interface TenantPackageResourceMapper extends BaseMapper<TenantPackageResourceEntity> {
    /**
     * 读取套餐包含的资源。
     * 按套餐编号获取现有资源授权集合。
     */
    Set<Long> selectAuthorizedResourceIds(@Param("packageId") Long packageId);
}

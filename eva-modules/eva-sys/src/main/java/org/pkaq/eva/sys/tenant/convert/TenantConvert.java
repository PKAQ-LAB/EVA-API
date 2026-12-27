package org.pkaq.eva.sys.tenant.convert;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.sys.tenant.bo.TenantAoeBo;
import org.pkaq.eva.sys.tenant.entity.TenantEntity;
import org.pkaq.eva.sys.tenant.vo.TenantDetailVo;
import org.pkaq.eva.sys.tenant.vo.TenantListVo;

/**
 * 映射租户配置与租户管理视图。
 * @author PKAQ
 */
@Mapper(config = MapConvertConfig.class, imports = {BaseEnum.class, FrozenEnumm.class})
public interface TenantConvert {

    /**
     * 转换租户维护资料。
     * 映射租户基本信息、授权截止日期与人数限额。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, bo == null ? null : bo.getFrozen()))")
    TenantEntity boToEntity(TenantAoeBo bo);

    /**
     * 输出租户详情。
     * 为租户维护页提供当前存储的配置。
     */
    TenantDetailVo entityToVo(TenantEntity entity);

    /**
     * 输出租户管理摘要。
     * 提取列表展示的租户标识、状态及授权信息。
     */
    TenantListVo entityToListVo(TenantEntity entity);
}

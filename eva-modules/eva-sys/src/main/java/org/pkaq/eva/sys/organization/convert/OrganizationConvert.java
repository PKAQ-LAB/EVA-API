package org.pkaq.eva.sys.organization.convert;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.sys.organization.bo.OrganizationAoeBo;
import org.pkaq.eva.sys.organization.entity.OrganizationEntity;
import org.pkaq.eva.sys.organization.vo.OrganizationDetailVo;
import org.pkaq.eva.sys.organization.vo.OrganizationListVo;

/**
 * 在组织节点参数、实体和展示模型之间转换。
 * @author PKAQ
 */
@Mapper(config = MapConvertConfig.class, imports = {BaseEnum.class, FrozenEnumm.class})
public interface OrganizationConvert {

    /**
     * 转换组织维护参数。
     * 提取名称、上级和顺序等信息用于新增或编辑。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, aoeBo.getFrozen()))")
    OrganizationEntity aoeBoToEntity(OrganizationAoeBo aoeBo);

    /**
     * 输出组织详情。
     * 整理节点资料及上级关系，供详情查看与编辑回填。
     */
    OrganizationDetailVo entityToDetailVo(OrganizationEntity entity);

    /**
     * 输出组织树节点。
     * 保留标识、层级和叶子状态，供树形列表展开。
     */
    List<OrganizationListVo> entityToListVo(List<OrganizationEntity> entities);
}

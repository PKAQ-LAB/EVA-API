package org.pkaq.eva.sys.role.convert;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.convert.Convert;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.role.bo.RoleAoeBo;
import org.pkaq.eva.sys.role.bo.RoleQueryBo;
import org.pkaq.eva.sys.role.entity.RoleEntity;
import org.pkaq.eva.sys.role.vo.RoleDetailVo;
import org.pkaq.eva.sys.role.vo.RoleGrantedModuleVo;
import org.pkaq.eva.sys.role.vo.RoleGrantedUserVo;
import org.pkaq.eva.sys.role.vo.RoleListVo;
import org.pkaq.eva.sys.user.vo.UserSimpleVo;

/**
 * 组装角色详情以及模块、用户授权视图。
 * @author PKAQ
 */
@Mapper(componentModel = "spring", config = MapConvertConfig.class, imports = {BaseEnum.class, FrozenEnumm.class})
public abstract class RoleConvert extends Convert {

    /**
     * 转换角色维护参数。
     * 映射角色基本信息、数据范围及指定岗位配置。
     */
    public abstract RoleEntity fromBo(RoleQueryBo queryBo);

    /**
     * 生成角色详情。
     * 还原数据范围和已选择岗位，供编辑与查看。
     */
    @Mapping(target = "dataPostIds", expression = "java(postIds(roleEntity == null ? null : "
            + "roleEntity.getDataPostIds()))")
    public abstract RoleDetailVo toVo(RoleEntity roleEntity);

    /**
     * 生成单行角色摘要。
     * 提取列表展示和操作状态所需字段。
     */
    @Mapping(target = "dataPostIds", expression = "java(postIds(roleEntity == null ? null : "
            + "roleEntity.getDataPostIds()))")
    public abstract RoleListVo toListItemVo(RoleEntity roleEntity);

    /**
     * 转换角色列表。
     * 按查询返回顺序整理每个角色的展示数据。
     */
    public abstract List<RoleListVo> toListVo(List<RoleEntity> roleEntities);

    /**
     * 转换角色维护参数。
     * 映射角色基本信息、数据范围及指定岗位配置。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, "
            + "roleAoeBo == null ? null : roleAoeBo.getFrozen()))")
    @Mapping(target = "dataPostIds", expression = "java(postCsv(roleAoeBo == null ? null : "
            + "roleAoeBo.getDataPostIds()))")
    public abstract RoleEntity fromBo(RoleAoeBo roleAoeBo);

    /**
     * 岗位接口数组显式转换为规范存储值，省略保持NULL。
     * 按编号排序并连接成稳定的存储文本。
     */
    protected String postCsv(List<Long> ids) {
        return ids == null ? null : ids.stream().sorted().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
    }

    /**
     * 历史空配置回显空集合，非法配置不得回显为有效候选。
     * 校验编号串格式后拆分，异常值不作为有效岗位。
     */
    protected List<Long> postIds(String value) {
        // 岗位范围只接受以逗号分隔的正整数编号
        if (value == null || !value.matches("[1-9][0-9]*(,[1-9][0-9]*)*")) {
            return List.of();
        }
        try {
            List<Long> ids = java.util.Arrays.stream(value.split(",", -1)).map(Long::valueOf).toList();
            return ids.stream().allMatch(id -> id > 0L) && ids.stream().distinct().count() == ids.size()
                    ? ids : List.of();
        } catch (NumberFormatException exception) {
            return List.of();
        }
    }

    /**
     * 转换角色模块集合。
     * 将模块记录映射为授权页面使用的节点。
     */
    public abstract List<RoleGrantedModuleVo> entityToModuleList(List<ModuleEntity> entities);

    /**
     * 转换已授模块。
     * 整理模块层级和本角色拥有的资源选择。
     */
    public abstract RoleGrantedModuleVo toGrantedModuleVo(Collection<ModuleDetailVo> modules,
                                                           Set<Long> checkedModuleIds);

    /**
     * 转换已授权用户。
     * 提取角色成员列表需要的账号资料。
     */
    public abstract RoleGrantedUserVo toGrantedUserVo(List<UserSimpleVo> users, Set<Long> checkedUser);

}

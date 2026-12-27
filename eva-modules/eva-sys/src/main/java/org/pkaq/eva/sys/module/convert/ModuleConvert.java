package org.pkaq.eva.sys.module.convert;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.eva.sys.module.ModuleActionKey;
import org.pkaq.eva.sys.module.bo.ModuleAoeBo;
import org.pkaq.eva.sys.module.bo.ModuleQueryBo;
import org.pkaq.eva.sys.module.bo.ModuleResourcesBo;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.pkaq.eva.sys.module.entity.ModuleResources;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.module.vo.ModuleListVo;
import org.pkaq.eva.sys.module.vo.ModuleMenuVo;
import org.pkaq.eva.sys.module.vo.ModuleResourcesVo;
import org.pkaq.eva.sys.user.vo.UserResourceVo;

/**
 * 映射模块维护参数、资源实体和菜单视图。
 * @author PKAQ
 */
@Mapper(config = MapConvertConfig.class, imports = {BaseEnum.class, FrozenEnumm.class})
public interface ModuleConvert {

    /**
     * 转换模块列表节点。
     * 提取路由、图标及层级属性供树形列表展示。
     */
    List<ModuleListVo> entityToListVo(List<ModuleEntity> entity);

    /**
     * 转换模块列表节点。
     * 提取路由、图标及层级属性供树形列表展示。
     */
    ModuleListVo entityToListVo(ModuleEntity entity);

    /**
     * 转换模块维护参数。
     * 映射模块基础信息，供后续父子关系和资源维护。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, bo.getFrozen()))")
    ModuleEntity boToEntity(ModuleAoeBo bo);

    /**
     * 转换模块维护参数。
     * 映射模块基础信息，供后续父子关系和资源维护。
     */
    ModuleEntity boToEntity(ModuleQueryBo bo);

    /**
     * 输出模块详情。
     * 整理当前模块可查看和回填的业务配置。
     */
    ModuleDetailVo entityToDetailVo(ModuleEntity entity);

    /**
     * 输出模块详情。
     * 整理当前模块可查看和回填的业务配置。
     */
    List<ModuleDetailVo> entityToDetailVo(List<ModuleEntity> entities);

    /**
     * 生成用户资源树。
     * 保留模块层级及用户可访问的资源信息。
     */
    List<UserResourceVo> moduleTreeToUserResourceVo(List<StdTreeEntity> treeModule);

    /**
     * 转换模块资源参数。
     * 将接口地址、请求类型和动作标识映射成资源记录。
     */
    List<ModuleResources> resourceBoToEntity(List<ModuleResourcesBo> resourceBo);

    /**
     * 返回资源定义。
     * 将已有资源转换为模块编辑与授权所需的明细。
     */
    List<ModuleResourcesVo> resourceEntityToVo(List<ModuleResources> resources);

    /**
     * 将模块详情树转换为前端菜单树。
     * 将模块路由、标题和图标整理为前端菜单节点。
     *
     * @param module 模块详情
     * @return 前端菜单
     */
    default ModuleMenuVo detailToMenuVo(ModuleDetailVo module) {
        // 没有模块详情时不构造菜单节点
        if (module == null) {
            return null;
        }
        ModuleMenuVo vo = new ModuleMenuVo();
        vo.setId(module.getId());
        vo.setCode(module.getCode());
        vo.setName(module.getName());
        vo.setPid(module.getPid());
        vo.setPath(module.getPath());
        vo.setIsleaf(module.getIsleaf());
        vo.setIcon(module.getIcon());
        vo.setRouteUrl(module.getRouteUrl());
        vo.setComponentUrl(module.getComponentUrl());
        vo.setSort(module.getSort());
        vo.setResources(resourcesToMenuVo(module.getResources()));

        // 使用原始子节点生成菜单，避免重复挂载
        if (module.getOriginChildren() != null) {
            vo.setChildren(module.getOriginChildren().stream()
                    .filter(ModuleDetailVo.class::isInstance)
                    .map(ModuleDetailVo.class::cast)
                    .map(this::detailToMenuVo)
                    .collect(Collectors.toList()));
        }
        return vo;
    }

    /**
     * 将模块详情树转换为用户资源树。
     * 把模块详情映射为用户资源视图。
     *
     * @param module 模块详情
     * @return 用户资源
     */
    default UserResourceVo detailToUserResourceVo(ModuleDetailVo module) {
        // 没有模块详情时不构造菜单节点
        if (module == null) {
            return null;
        }
        UserResourceVo vo = new UserResourceVo();
        vo.setId(module.getId());
        vo.setPid(module.getPid());
        vo.setRouteurl(module.getRouteUrl());
        vo.setModelurl(module.getComponentUrl());
        vo.setResources(module.getResources());
        List<UserResourceVo> children = module.getOriginChildren() == null
                ? Collections.emptyList()
                : module.getOriginChildren().stream()
                        .filter(ModuleDetailVo.class::isInstance)
                        .map(ModuleDetailVo.class::cast)
                        .map(this::detailToUserResourceVo)
                        .collect(Collectors.toList());

        // 仅在存在下级资源时设置子资源集合
        if (!children.isEmpty()) {
            vo.setChildren(children);
        }
        return vo;
    }

    /**
     * 将模块资源转换为菜单资源。
     * 从资源配置中提取供页面按钮使用的动作键。
     *
     * @param resources 模块资源
     * @return 菜单资源
     */
    default List<String> resourcesToMenuVo(List<ModuleResourcesVo> resources) {
        // 没有授权资源时返回空菜单
        if (resources == null) {
            return Collections.emptyList();
        }
        return resources.stream().map(resource ->
                ModuleActionKey.normalize(resource.getActionKey()))
                .filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
    }
}

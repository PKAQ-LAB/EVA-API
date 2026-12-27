package org.pkaq.eva.sys.role.service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.mybatis.util.TreeHelper;
import org.pkaq.eva.sys.module.convert.ModuleConvert;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.pkaq.eva.sys.module.entity.ModuleResources;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.module.vo.ModuleResourcesVo;
import org.pkaq.eva.sys.role.convert.RoleConvert;
import org.pkaq.eva.sys.role.vo.RoleGrantedModuleVo;

/**
 * 根据已经核验的模块和资源组装角色授权树。
 * 不读取数据库，也不改变授权边界。
 */
@RequiredArgsConstructor
final class RoleGrantTree {
    // 模块与资源展示模型转换
    private final ModuleConvert moduleConvert;

    // 授权结果转换
    private final RoleConvert roleConvert;

    /**
     * 整理角色模块授权节点。
     * 组合模块定义、可选资源和当前选中状态。
     */
    RoleGrantedModuleVo buildVisible(List<ModuleEntity> modules, List<ModuleResources> resources) {
        Set<Long> visibleModuleIds = resources.stream()
                .map(ModuleResources::getMainId)
                .collect(Collectors.toSet());
        Map<Long, ModuleEntity> allModules = modules.stream()
                .collect(Collectors.toMap(ModuleEntity::getId, item -> item, (left, right) -> left));
        Set<Long> pending = new HashSet<>(visibleModuleIds);

        // 沿授权模块向上补齐菜单树所需的祖先
        while (!pending.isEmpty()) {
            Long moduleId = pending.iterator().next();
            pending.remove(moduleId);
            ModuleEntity module = allModules.get(moduleId);

            // 仅将尚未访问的有效父模块加入待处理集合
            if (module != null && module.getPid() != null && module.getPid() != 0L
                    && visibleModuleIds.add(module.getPid())) {
                pending.add(module.getPid());
            }
        }
        return build(modules.stream()
                .filter(module -> visibleModuleIds.contains(module.getId()))
                .toList(), resources);
    }

    /**
     * 挂接模块资源和勾选状态。
     * 单体与租户模式共用组装流程，调用方负责限定可见模块集合。
     */
    RoleGrantedModuleVo build(List<ModuleEntity> modules, List<ModuleResources> resources) {
        Map<Long, ModuleDetailVo> moduleMap = moduleConvert.entityToDetailVo(modules).stream()
                .collect(Collectors.toMap(ModuleDetailVo::getId, item -> item,
                        (left, right) -> left, LinkedHashMap::new));
        List<ModuleResourcesVo> resourceVos = this.moduleConvert.resourceEntityToVo(resources);
        Map<Long, List<ModuleResourcesVo>> resourceMap = resourceVos.stream()
                .collect(Collectors.groupingBy(ModuleResourcesVo::getMainId, LinkedHashMap::new, Collectors.toList()));
        Set<Long> moduleChecked = new HashSet<>();
        resourceMap.forEach((moduleId, moduleResources) -> {
            ModuleDetailVo module = moduleMap.get(moduleId);

            // 将资源列表挂载到已加载的对应模块
            if (module != null) {
                module.setResources(moduleResources);

                // 模块下任一资源已授权时标记模块为选中
                if (moduleResources.stream().anyMatch(this::isCheckedResource)) {
                    moduleChecked.add(moduleId);
                }
            }
        });
        return this.roleConvert.toGrantedModuleVo(TreeHelper.buildTree(moduleMap.values()), moduleChecked);
    }

    /**
     * 判断资源是否已选。
     * 只接收明确勾选的有效资源对象。
     */
    private boolean isCheckedResource(ModuleResourcesVo resource) {
        return resource != null && resource.getChecked() != null && resource.getChecked() == 1;
    }
}

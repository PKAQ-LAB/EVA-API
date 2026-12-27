package org.pkaq.eva.sys.module.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.event.ModuleResourceChangedEvent.ChangeReason;
import org.pkaq.eva.access.event.ModuleResourceChangedEvent;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.util.TreeHelper;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.module.ModuleActionKey;
import org.pkaq.eva.sys.module.bo.ModuleAoeBo;
import org.pkaq.eva.sys.module.bo.ModuleFrozenBo;
import org.pkaq.eva.sys.module.bo.ModuleQueryBo;
import org.pkaq.eva.sys.module.bo.ModuleResourcesBo;
import org.pkaq.eva.sys.module.bo.ModuleSortBo;
import org.pkaq.eva.sys.module.convert.ModuleConvert;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.pkaq.eva.sys.module.entity.ModuleResources;
import org.pkaq.eva.sys.module.enums.ResourceTypeEnum;
import org.pkaq.eva.sys.module.mapper.ModuleMapper;
import org.pkaq.eva.sys.module.mapper.ModuleResourceMapper;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.module.vo.ModuleMenuVo;
import org.pkaq.eva.sys.module.vo.ModuleResourcesVo;
import org.pkaq.eva.sys.role.mapper.RoleResourceMapper;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 模块管理服务。
 * <p>
 * 维护模块树、模块资源子表、角色资源引用以及资源缓存重建事件。
 * 树形字段规则：根节点 pid 为 0，path 记录节点 id 路径，sort 仅在同级内排序，isleaf 由服务端维护。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class ModuleService extends StdService<ModuleMapper, ModuleEntity> {
    /** 根节点 pid，与数据库默认值保持一致。 */
    private static final long ROOT_PID = 0L;

    // 模块资源数据访问接口
    private final ModuleResourceMapper moduleResourceMapper;

    // 角色与资源授权关系数据访问接口
    private final RoleResourceMapper roleResourceMapper;

    // 业务数据与持久化模型转换器
    private final ModuleConvert convert;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;


    /**
     * 删除模块，并清理模块资源、角色资源关系以及刷新父节点叶子状态。
     * 核验可编辑状态并同步处理父节点标记和关联授权。
     *
     * @param ids 模块 id 集合
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void deleteModule(Set<Long> ids) {
        // 没有选中模块时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }

        ensureModulesEditable(ids);


        List<ModuleEntity> leafList = this.mapper.selectList(new LambdaQueryWrapper<ModuleEntity>()
                .in(ModuleEntity::getPid, ids));

        // 存在未处理的下级模块时阻止删除父级
        if (!CollectionUtils.isEmpty(leafList)) {
            String nameStr = leafList.stream()
                    .map(ModuleEntity::getName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
            CommonCodes.CHILD_EXIST.newException(nameStr);
            return;
        }


        Set<Long> originPids = this.mapper.selectList(
                        new LambdaQueryWrapper<ModuleEntity>()
                                .select(ModuleEntity::getPid)
                                .in(ModuleEntity::getId, ids))
                .stream()
                .map(ModuleEntity::getPid)
                .filter(pid -> pid != ROOT_PID)
                .collect(Collectors.toSet());

        Set<Long> affectedRoleIds = this.roleResourceMapper.selectRoleIdsByModuleIds(ids);

        try {
            // 业务处理
            this.roleResourceMapper.deleteByModuleIds(ids);
            // 业务处理
            this.moduleResourceMapper.delete(new LambdaUpdateWrapper<ModuleResources>()
                    .in(ModuleResources::getMainId, ids));
            // 业务处理
            this.mapper.deleteByIds(ids);
        } catch (Exception e) {
            throw new BizException(SysCodes.MODULE_RESOURCE_USED);
        }

        refreshParentLeaf(originPids);
        publishModuleResourceChanged(affectedRoleIds, ChangeReason.MODULE_DELETED);
        this.eventPublisher.publishEvent(ClientVersionChanges.globalMenu());
        this.eventPublisher.publishEvent(ClientVersionChanges.globalPermissions());
    }

    /**
     * 新增或编辑模块，并同步资源子表。
     * <p>
     * 新增时服务端生成 id、path、sort、isleaf；编辑更换父节点时重算自身和子孙 path。
     * 冻结状态通过 {@link #switchFrozen(ModuleFrozenBo)} 维护，编辑接口不处理 frozen。
     *
     * @param bo 模块新增编辑参数
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void editModule(ModuleAoeBo bo) {
        ModuleEntity module = this.convert.boToEntity(bo);

        // 未指定上级时将模块放在根层级
        if (module.getPid() == null) {
            module.setPid(ROOT_PID);
        }

        Long moduleId = module.getId();
        long pid = module.getPid();
        boolean isNew = moduleId == null || moduleId == 0L;
        boolean isRoot = pid == ROOT_PID;

        // 新建模块时分配独立编号
        if (isNew) {
            moduleId = IdWorker.getId();
            module.setId(moduleId);
            module.setIsleaf(true);
            module.setPath(buildPath(pid, moduleId, isRoot));
            module.setSort(nextSort(pid));
            this.mapper.insert(module);

            // 业务处理
            if (!isRoot) {
                setParentLeaf(pid, false);
            }
        } else {
            ModuleEntity origin = this.mapper.selectById(moduleId);

            // 找不到原模块时禁止继续编辑
            if (origin == null) {
                CommonCodes.CAN_NOT_FIND_RECORD.newException(moduleId);
                return;
            }
            ensureModuleEditable(origin);
            module.setFrozen(origin.getFrozen());

            // 上级变化时先校验新父节点是否合法
            if (origin.getPid() != pid) {
                assertValidParent(origin, pid);
                handleParentChange(module, origin, isRoot);
            } else {
                // 未更换父节点时保留原路径和排序
                module.setPath(origin.getPath());
                module.setSort(origin.getSort());
                this.mapper.updateById(module);
            }
        }

        // 更新资源定义
        ResourceDiffResult diffResult = handleResources(moduleId, bo.getResources());

        // 资源规则变更后定位需要刷新授权的角色
        if (!diffResult.changedIds().isEmpty()) {
            Set<Long> affectedRoleIds = this.roleResourceMapper.selectRoleIdsByResourceIds(diffResult.changedIds());

            // 同步清理已删除资源对应的角色授权关系
            if (!diffResult.deletedIds().isEmpty()) {
                this.roleResourceMapper.deleteByResourceIds(diffResult.deletedIds());
            }
            publishModuleResourceChanged(affectedRoleIds, ChangeReason.MODULE_RESOURCE_CHANGED);
        }
        // 新增资源尚无角色引用，也必须刷新共享资源定义。
        this.eventPublisher.publishEvent(ClientVersionChanges.globalMenu());

        // 保存涉及资源时通知客户端刷新权限
        if (!CollectionUtils.isEmpty(bo.getResources()) || !diffResult.changedIds().isEmpty()) {
            this.eventPublisher.publishEvent(ClientVersionChanges.globalPermissions());
        }
    }

    /**
     * 查询模块详情，并附带资源列表。
     * 加载模块定义并补齐关联的接口资源。
     *
     * @param id 模块 id
     * @return 模块详情
     */
    @Transactional(readOnly = true)
    public ModuleDetailVo getModule(Long id) {
        // 查询模块详情必须指定有效编号
        if (0 == id) {
            CommonCodes.PARAM_ERROR.newException();
        }

        // 通用 get 已执行视图转换，详情查询必须直接读取实体后使用模块转换器。
        ModuleEntity entity = this.mapper.selectById(id);

        // 模块不存在时终止详情查询
        if (null == entity) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
        }
        ModuleDetailVo md = this.convert.entityToDetailVo(entity);

        List<ModuleResources> resources = this.moduleResourceMapper.selectList(
                new LambdaQueryWrapper<ModuleResources>().eq(ModuleResources::getMainId, id));
        md.setResources(this.convert.resourceEntityToVo(resources));

        return md;
    }

    /**
     * 查询模块树，可按需附带资源列表。
     * 按查询条件组织模块及其上下级关系。
     */
    @Transactional(readOnly = true)
    public Collection<ModuleDetailVo> list(ModuleQueryBo queryBo, boolean withResource) {
        Map<Long, ModuleDetailVo> moduleMap = toDetailMap(this.mapper.selectModuleMapList(queryBo));

        // 没有可用模块时无需构建层级
        if (CollectionUtils.isEmpty(moduleMap)) {
            return Collections.emptyList();
        }

        // 仅在要求返回资源时加载模块资源
        if (withResource) {
            this.handleFetchResource(moduleMap);
        }

        return TreeHelper.buildTree(moduleMap.values());
    }

    /**
     * 查询用户已授权的模块树，并附带资源列表。
     * 基于用户角色关系组织可用模块及资源。
     */
    public Collection<ModuleDetailVo> fetchUserModules(Long uid) {
        Map<Long, ModuleDetailVo> moduleMap = toDetailMap(this.mapper.listGrantedModules(uid));

        // 没有可用模块时无需构建层级
        if (CollectionUtils.isEmpty(moduleMap)) {
            return Collections.emptyList();
        }

        this.handleFetchResource(moduleMap);
        return TreeHelper.buildTree(moduleMap.values());
    }

    /**
     * 查询前端菜单树，仅返回菜单渲染和权限判断所需字段。
     * 将可访问模块转换为导航树并附加对应动作标识。
     *
     * @param uid 用户ID
     * @return 前端菜单树
     */
    public Collection<ModuleMenuVo> fetchUserMenus(Long uid) {
        Collection<ModuleDetailVo> modules = this.fetchUserModules(uid);

        // 没有授权模块时返回空菜单
        if (CollectionUtils.isEmpty(modules)) {
            return Collections.emptyList();
        }
        return modules.stream()
                .map(this.convert::detailToMenuVo)
                .collect(Collectors.toList());
    }

    /**
     * 调整模块同级排序。
     * 更新相关节点顺序并保持层级关系一致。
     *
     * @param bo 排序参数，包含模块 id、原排序值和目标排序值
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void sortModule(ModuleSortBo bo) {
        // 排序前必须指定目标模块
        if (bo == null || bo.getId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        ModuleEntity self = this.mapper.selectById(bo.getId());

        // 目标模块不存在时拒绝调整顺序
        if (self == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(bo.getId());
            return;
        }
        ensureModuleEditable(self);

        // 排序位置未发生变化时省略写入
        if (bo.getOldSort() == bo.getNewSort()) {
            return;
        }
        this.mapper.updateSort(bo.getId(), self.getPid(), bo.getOldSort(), bo.getNewSort());
        this.eventPublisher.publishEvent(ClientVersionChanges.globalMenu());
    }

    /**
     * 校验同级模块 code 是否重复。
     * 根据当前模块及目标值排除自身后查重。
     */
    public boolean checkUnique(ModuleAoeBo module) {
        // 没有模块编码时无需检查是否重复
        if (module == null || module.getCode() == null || module.getCode().isEmpty()) {
            return false;
        }
        long pid = module.getPid() == null ? ROOT_PID : module.getPid();
        LambdaQueryWrapper<ModuleEntity> wrapper = new LambdaQueryWrapper<ModuleEntity>()
                .eq(ModuleEntity::getCode, module.getCode())
                .eq(ModuleEntity::getPid, pid);

        // 业务处理
        if (module.getId() != null && module.getId() != 0L) {
            wrapper.ne(ModuleEntity::getId, module.getId());
        }
        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 设置模块冻结状态，并级联更新子节点。
     * <p>
     * 父节点冻结后子节点全部冻结；父节点未解冻时，子节点不允许单独解冻。
     *
     * @param bo 模块 id 集合和目标冻结状态
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void switchFrozen(ModuleFrozenBo bo) {
        // 缺少目标模块或状态时跳过切换
        if (bo == null || CollectionUtils.isEmpty(bo.getParam()) || bo.getFrozen() == null) {
            return;
        }
        FrozenEnumm target;

        // 将冻结指令转换为模块冻结状态
        if (FrozenEnumm.FROZEN.getCode().equals(bo.getFrozen())) {
            target = FrozenEnumm.FROZEN;
        }
        // 将解冻指令转换为模块可用状态
        else if (FrozenEnumm.UN_FROZEN.getCode().equals(bo.getFrozen())) {
            target = FrozenEnumm.UN_FROZEN;
        } else {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        boolean changed = false;

        // 逐个校验选中模块能否切换状态
        for (Long id : bo.getParam()) {
            ModuleEntity self = this.mapper.selectById(id);

            // 跳过不存在和受只读保护的模块
            if (self == null || self.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }

            // 已处于目标状态的模块无需重复更新
            if (self.getFrozen() == target) {
                continue;
            }

            // 业务处理
            if (target == FrozenEnumm.UN_FROZEN && self.getPid() != ROOT_PID) {
                ModuleEntity parent = this.mapper.selectById(self.getPid());

                // 父模块被冻结时不单独启用下级
                if (parent != null && parent.getFrozen() == FrozenEnumm.FROZEN) {
                    continue;
                }
            }
            this.mapper.cascadeFrozen(id, self.getPath(), target.getCode());
            changed = true;
        }

        // 仅在模块状态实际改变后通知客户端刷新
        if (changed) {
            this.eventPublisher.publishEvent(ClientVersionChanges.globalMenu());
            this.eventPublisher.publishEvent(ClientVersionChanges.globalPermissions());
        }
    }

    // ------------------------------------------------------------------

    /**
     * 构建节点 path，根节点格式为 /{id}，子节点格式为 {parentPath}/{id}。
     * 根节点直接使用自身编号，子节点在父路径后追加自身编号。
     */
    private String buildPath(long pid, long id, boolean isRoot) {
        // 顶级模块从自身编号开始构建树路径
        if (isRoot) {
            return "/" + id;
        }
        ModuleEntity parent = this.mapper.selectById(pid);

        // 父级或祖先路径缺失时禁止拼接下级路径
        if (parent == null || parent.getPath() == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(pid);
            return null;
        }
        return parent.getPath() + "/" + id;
    }

    /**
     * 获取同级节点下一个排序值。
     * 读取同一上级下的最大序号并向后排列。
     */
    private double nextSort(long pid) {
        Integer maxSort = this.mapper.listOrder(pid);
        return (maxSort == null ? 0 : maxSort) + 1;
    }

    /**
     * 设置父节点叶子状态。
     * 新增或迁入子模块时同步上级节点状态。
     */
    private void setParentLeaf(long pid, boolean isleaf) {
        this.mapper.update(null, new LambdaUpdateWrapper<ModuleEntity>()
                .eq(ModuleEntity::getId, pid)
                .set(ModuleEntity::getIsleaf, isleaf));
    }

    /**
     * 删除或迁移节点后，刷新旧父节点的叶子状态。
     * 根据现有下级数量处理删除和迁出后的节点状态。
     */
    private void refreshParentLeaf(Set<Long> parentIds) {
        // 没有受影响的上级时跳过叶子检查
        if (CollectionUtils.isEmpty(parentIds)) {
            return;
        }

        // 逐个重新统计受影响父模块的下级数量
        for (Long pid : parentIds) {
            Long childCount = this.mapper.selectCount(new LambdaQueryWrapper<ModuleEntity>()
                    .eq(ModuleEntity::getPid, pid));

            // 最后一个下级移除后恢复叶子标记
            if (childCount == null || childCount == 0L) {
                setParentLeaf(pid, true);
            }
        }
    }

    /**
     * 更换父节点时刷新当前节点、子孙节点路径以及新旧父节点叶子状态。
     * 校验目标位置并维护新旧上级及后代关系。
     */
    private void handleParentChange(ModuleEntity module, ModuleEntity origin, boolean isRoot) {
        long moduleId = module.getId();
        long newPid = module.getPid();
        long oldPid = origin.getPid();
        String oldPath = origin.getPath();

        String newPath = buildPath(newPid, moduleId, isRoot);
        module.setPath(newPath);
        module.setSort(nextSort(newPid));
        this.mapper.updateById(module);

        // 业务处理
        if (oldPath != null && !oldPath.isEmpty()) {
            this.mapper.refreshPath(oldPath, oldPath.length(), newPath);
        }

        // 原上级仍为实际模块时重新计算叶子状态
        if (oldPid != ROOT_PID) {
            refreshParentLeaf(Set.of(oldPid));
        }

        // 移入实际父模块后将其标记为非叶子
        if (!isRoot) {
            setParentLeaf(newPid, false);
        }
    }

    /**
     * 批量装载模块资源列表。
     * 读取关联的资源定义并补入模块视图。
     */
    private void handleFetchResource(Map<Long, ModuleDetailVo> moduleMap) {
        List<ModuleResources> resourceList = this.moduleResourceMapper.selectList(
                new LambdaQueryWrapper<ModuleResources>()
                        .select(ModuleResources::getId,
                                ModuleResources::getMainId,
                                ModuleResources::getCode,
                                ModuleResources::getResourceDesc,
                                ModuleResources::getResourceUrl,
                                ModuleResources::getResourceType,
                                ModuleResources::getSort)
                        .in(ModuleResources::getMainId, moduleMap.keySet())
                        .orderByAsc(ModuleResources::getMainId, ModuleResources::getSort, ModuleResources::getId));

        Map<Long, List<ModuleResources>> grouped = resourceList.stream()
                .collect(Collectors.groupingBy(ModuleResources::getMainId));

        grouped.forEach((moduleId, resources) -> {
            ModuleDetailVo moduleVo = moduleMap.get(moduleId);

            // 仅向已加载的模块挂载对应资源
            if (moduleVo != null) {
                moduleVo.setResources(this.convert.resourceEntityToVo(resources));
            }
        });
    }

    /**
     * 反查授权模块。
     * 根据已授资源编号确定对应的模块集合。
     */
    public Collection<ModuleDetailVo> fetchModulesByResourceIds(Set<Long> resourceIds) {
        // 没有资源授权时不反查模块
        if (CollectionUtils.isEmpty(resourceIds)) {
            return Collections.emptyList();
        }
        Map<Long, ModuleDetailVo> moduleMap = toDetailMap(this.mapper.listModulesByResourceIds(resourceIds));

        // 没有可用模块时无需构建层级
        if (CollectionUtils.isEmpty(moduleMap)) {
            return Collections.emptyList();
        }
        List<ModuleResources> resources = this.moduleResourceMapper.selectList(
                new LambdaQueryWrapper<ModuleResources>()
                        .in(ModuleResources::getId, resourceIds)
                        .orderByAsc(ModuleResources::getSort));
        Map<Long, List<ModuleResourcesVo>> grouped = this.convert.resourceEntityToVo(resources).stream()
                .collect(Collectors.groupingBy(ModuleResourcesVo::getMainId));
        moduleMap.forEach((moduleId, module) -> module.setResources(
                grouped.getOrDefault(moduleId, Collections.emptyList())));
        return TreeHelper.buildTree(moduleMap.values());
    }

    /**
     * 禁止将节点移动到自身或其任一后代节点下。
     * 阻止选择自身或后代为上级而形成循环。
     */
    private void assertValidParent(ModuleEntity origin, long newPid) {
        // 禁止将模块本身设为上级
        if (newPid == origin.getId()) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        // 移动到根层级无需查询父模块
        if (newPid == ROOT_PID) {
            return;
        }
        ModuleEntity parent = this.mapper.selectById(newPid);

        // 新上级必须是已存在的模块
        if (parent == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(newPid);
            return;
        }
        String originPath = origin.getPath();
        String parentPath = parent.getPath();

        // 禁止将模块移入自身或后代节点以避免成环
        if (originPath != null && parentPath != null
                && (parentPath.equals(originPath) || parentPath.startsWith(originPath + "/"))) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 将 Mapper 返回的实体映射转换为 Service 输出视图映射。
     * 按标识组织转换后的模块资料，便于还原层级。
     */
    private Map<Long, ModuleDetailVo> toDetailMap(Map<Long, ModuleEntity> entityMap) {
        // 没有模块实体时返回空详情映射
        if (CollectionUtils.isEmpty(entityMap)) {
            return Collections.emptyMap();
        }
        return this.convert.entityToDetailVo(new ArrayList<>(entityMap.values())).stream()
                .collect(Collectors.toMap(ModuleDetailVo::getId, item -> item,
                        (left, right) -> left, LinkedHashMap::new));
    }

    /**
     * 差异同步资源子表。
     * <p>
     * 入参存在 id 时更新原记录；未传 id 时按资源唯一键去重后新增；数据库中未出现在入参中的资源会被删除。
     */
    private ResourceDiffResult handleResources(long moduleId, List<ModuleResourcesBo> resources) {
        // 未提交资源字段时保留原有资源及授权
        if (resources == null) {
            return ResourceDiffResult.empty();
        }
        List<ModuleResources> existingList = this.moduleResourceMapper.selectList(
                new LambdaQueryWrapper<ModuleResources>().eq(ModuleResources::getMainId, moduleId));
        Map<Long, ModuleResources> existingMap = existingList.stream()
                .collect(Collectors.toMap(ModuleResources::getId, item -> item));
        Set<Long> existingIds = new HashSet<>(existingMap.keySet());

        Set<Long> retainedIds = new HashSet<>();
        Set<Long> changedIds = new HashSet<>();
        double nextSort = existingList.stream()
                .map(ModuleResources::getSort)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .max()
                .orElse(0D) + 1D;

        // 提交资源非空时先去重再计算变更
        if (!CollectionUtils.isEmpty(resources)) {
            List<ModuleResourcesBo> distinct = distinctResources(resources);
            Set<Long> actionKeySubmittedIds = distinct.stream().filter(ModuleResourcesBo::isActionKeySubmitted)
                    .map(ModuleResourcesBo::getId).collect(Collectors.toSet());
            List<ModuleResources> incoming = this.convert.resourceBoToEntity(distinct);

            // 逐项区分新增资源与已有资源更新
            for (ModuleResources r : incoming) {
                // 已有资源按原编号读取维护前的属性
                if (r.getId() != null && r.getId() != 0L && existingIds.contains(r.getId())) {
                    ModuleResources existing = existingMap.get(r.getId());

                    // 禁止通过当前模块修改其他模块的资源
                    if (!Objects.equals(existing.getMainId(), moduleId)) {
                        CommonCodes.PARAM_ERROR.newException();
                        continue;
                    }
                    r.setMainId(moduleId);

                    // 未显式提交操作键时沿用原有按钮映射
                    if (!actionKeySubmittedIds.contains(r.getId())) {
                        r.setActionKey(existing.getActionKey());
                    }
                    normalizeResourceForSave(r, existing.getSort(), nextSort);
                    this.moduleResourceMapper.updateById(r);
                    retainedIds.add(r.getId());
                    changedIds.add(r.getId());
                } else {
                    r.setId(null);
                    r.setMainId(moduleId);
                    normalizeResourceForSave(r, null, nextSort);
                    nextSort = r.getSort() + 1D;
                    this.moduleResourceMapper.insert(r);
                }
            }
        }


        Set<Long> toDelete = new HashSet<>(existingIds);
        toDelete.removeAll(retainedIds);

        // 仅清理本次从模块中移除的资源
        if (!toDelete.isEmpty()) {
            this.moduleResourceMapper.delete(new LambdaUpdateWrapper<ModuleResources>()
                    .in(ModuleResources::getId, toDelete));
            changedIds.addAll(toDelete);
        }
        return new ResourceDiffResult(toDelete, changedIds);
    }

    /**
     * 按 id 或新资源唯一键去重，避免同一次提交重复更新或插入。
     * 依据已有标识和新增资源的业务特征区分明细。
     */
    private List<ModuleResourcesBo> distinctResources(List<ModuleResourcesBo> resources) {
        Map<String, ModuleResourcesBo> resourceMap = new LinkedHashMap<>();

        // 逐项检查提交的模块资源并剔除重复配置
        for (ModuleResourcesBo resource : resources) {
            // 忽略资源集合中的空元素
            if (resource == null) {
                continue;
            }
            String key = resource.getId() != null && resource.getId() != 0L
                    ? "ID:" + resource.getId()
                    : buildNewResourceKey(resource);
            resourceMap.putIfAbsent(key, resource);
        }
        return new ArrayList<>(resourceMap.values());
    }

    /**
     * 生成新增资源判重依据。
     * 优先使用编码，缺失时按接口特征构造临时键。
     */
    private String buildNewResourceKey(ModuleResourcesBo resource) {
        // 新资源优先按业务编码去重
        if (hasText(resource.getCode())) {
            return "NEW_CODE:" + resource.getCode().trim();
        }
        String actionKey = ModuleActionKey.normalize(resource.getActionKey());

        // 没有编码时使用操作键参与新资源判重
        if (actionKey != null) {
            return "NEW_ACTION:" + resource.getResourceType() + ":" + actionKey + ":" + resource.getResourceUrl();
        }
        return "NEW:" + resource.getResourceType() + ":" + resource.getResourceUrl();
    }

    /**
     * 规范待保存资源。
     * 统一动作键、类型及接口描述的输入格式。
     */
    private void normalizeResourceForSave(ModuleResources resource, Double oldSort, double nextSort) {
        resource.setActionKey(ModuleActionKey.normalize(resource.getActionKey()));
        resource.setResourceType(ResourceTypeEnum.normalize(resource.getResourceType()));

        // 未提供有效排序时沿用原顺序或分配默认值
        if (resource.getSort() == null || resource.getSort() <= 0D) {
            resource.setSort(oldSort == null || oldSort <= 0D ? nextSort : oldSort);
        }

        // 保存前移除资源编码中的首尾空格
        if (hasText(resource.getCode())) {
            resource.setCode(resource.getCode().trim());
        }

        // 保存前规范化资源的请求地址
        if (hasText(resource.getResourceUrl())) {
            resource.setResourceUrl(resource.getResourceUrl().trim());
        }
    }

    /**
     * 通知模块资源变更。
     * 把受影响的资源授权范围交给监听器刷新。
     */
    private void publishModuleResourceChanged(Set<Long> roleIds, ChangeReason reason) {
        // 没有角色受到影响时无需发布角色授权变更
        if (CollectionUtils.isEmpty(roleIds)) {
            return;
        }
        this.eventPublisher.publishEvent(new ModuleResourceChangedEvent(this, roleIds, reason));
    }

    /**
     * 判断模块配置是否填写。
     * 排除空值和仅含空白的字符串。
     */
    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /**
     * 批量校验模块维护资格。
     * 逐项排除只读模块，避免部分修改。
     */
    private void ensureModulesEditable(Set<Long> ids) {
        long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<ModuleEntity>()
                .in(ModuleEntity::getId, ids)
                .eq(ModuleEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 本批包含只读模块时禁止修改
        if (readOnlyCount > 0) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 保护内置只读模块。
     * 模块禁止编辑时拒绝当前变更。
     */
    private void ensureModuleEditable(ModuleEntity entity) {
        // 禁止修改只读模块
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 区分被移除和发生变更的资源，供授权清理与缓存失效处理。
     */
    private record ResourceDiffResult(
            // 本次移除的资源 ID 集合
            Set<Long> deletedIds,
            // 本次变更的存量资源 ID 集合
            Set<Long> changedIds) {

        /**
         * 表示没有资源差异。
         * 返回空的变更集合，避免触发不必要的授权处理。
         */
        private static ResourceDiffResult empty() {
            return new ResourceDiffResult(Collections.emptySet(), Collections.emptySet());
        }
    }
}

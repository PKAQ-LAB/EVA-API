package org.pkaq.eva.sys.organization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.util.TreeHelper;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.organization.bo.OrganizationAoeBo;
import org.pkaq.eva.sys.organization.bo.OrganizationFrozenBo;
import org.pkaq.eva.sys.organization.bo.OrganizationQueryBo;
import org.pkaq.eva.sys.organization.bo.OrganizationSortBo;
import org.pkaq.eva.sys.organization.convert.OrganizationConvert;
import org.pkaq.eva.sys.organization.entity.OrganizationEntity;
import org.pkaq.eva.sys.organization.mapper.OrganizationMapper;
import org.pkaq.eva.sys.organization.vo.OrganizationDetailVo;
import org.pkaq.eva.sys.organization.vo.OrganizationListVo;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 组织管理服务。
 * <p>
 * 维护组织树的增删改查、冻结、同级排序和 path/isleaf 等树形字段。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class OrganizationService extends StdService<OrganizationMapper, OrganizationEntity> {
    /** 根节点 pid，与数据库默认值保持一致。 */
    private static final long ROOT_PID = 0L;

    // 组织模型转换器
    private final OrganizationConvert organizationConvert;

    // 用户账号及档案数据访问接口
    private final UserMapper userMapper;

    /**
     * 校验同级组织 code 或名称是否重复。
     * 按输入条件查重，编辑时区分当前节点和其他节点。
     *
     * @return true 表示已存在
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public boolean checkUnique(OrganizationAoeBo bo) {
        // 未提供组织信息时不执行重复检查
        if (bo == null) {
            return false;
        }
        long pid = bo.getPid() == null ? ROOT_PID : bo.getPid();
        boolean hasCode = bo.getCode() != null && !bo.getCode().isEmpty();
        boolean hasName = bo.getName() != null && !bo.getName().isEmpty();

        // 组织编码和名称均为空时跳过判重
        if (!hasCode && !hasName) {
            return false;
        }
        LambdaQueryWrapper<OrganizationEntity> wrapper = new LambdaQueryWrapper<OrganizationEntity>()
                .eq(OrganizationEntity::getPid, pid)
                .and(w -> {
                    // 提供组织编码时按编码精确查重
                    if (hasCode) {
                        w.eq(OrganizationEntity::getCode, bo.getCode());
                    }

                    // 编码或名称任一重复均视为冲突
                    if (hasCode && hasName) {
                        w.or();
                    }

                    // 提供组织名称时一并检查重名
                    if (hasName) {
                        w.eq(OrganizationEntity::getName, bo.getName());
                    }
                });

        // 编辑组织时排除当前记录自身
        if (bo.getId() != null && bo.getId() != 0L) {
            wrapper.ne(OrganizationEntity::getId, bo.getId());
        }
        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 查询。
     * 按筛选条件取得当前允许访问的组织节点。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public Collection<OrganizationListVo> list(OrganizationQueryBo queryBo) {
        List<OrganizationListVo> orgList = this.organizationConvert.entityToListVo(
                this.mapper.selectOrgMapList(queryBo));
        return TreeHelper.buildTree(orgList);
    }

    /**
     * 新增或编辑组织。
     * 区分新增与编辑，处理上级、排序和层级路径。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void edit(OrganizationAoeBo bo) {
        OrganizationEntity org = this.organizationConvert.aoeBoToEntity(bo);

        // 没有指定上级时按顶级组织处理
        if (org.getPid() == null) {
            org.setPid(ROOT_PID);
        }

        Long orgId = org.getId();
        long pid = org.getPid();
        boolean isNew = orgId == null || orgId == 0L;
        boolean isRoot = pid == ROOT_PID;

        // 新增组织时分配编号并建立树层级
        if (isNew) {
            orgId = IdWorker.getId();
            org.setId(orgId);
            org.setIsleaf(true);
            org.setPath(buildPath(pid, orgId, isRoot));
            org.setSort(nextSort(pid));
            this.mapper.insert(org);

            // 新增下级后父组织不再是叶子
            if (!isRoot) {
                setParentLeaf(pid, false);
            }
            return;
        }

        OrganizationEntity origin = this.mapper.selectById(orgId);

        // 原组织不存在时禁止提交编辑
        if (origin == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(orgId);
            return;
        }
        ensureOrganizationEditable(origin);
        org.setFrozen(origin.getFrozen());

        // 更换上级前校验目标组织，防止循环挂载
        if (!Objects.equals(origin.getPid(), pid)) {
            assertValidParent(origin, pid);
            handleParentChange(org, origin, isRoot);
            return;
        }

        org.setPath(origin.getPath());
        org.setSort(origin.getSort());
        this.mapper.updateById(org);
    }

    /**
     * 查询组织详情。
     * 按编号读取节点并转换为维护视图。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public OrganizationDetailVo get(Long id) {
        OrganizationEntity entity = this.mapper.selectById(id);

        // 组织不存在时终止详情查询
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        OrganizationDetailVo vo = this.organizationConvert.entityToDetailVo(entity);

        // 非顶级组织需补充上级展示信息
        if (entity.getPid() != null && entity.getPid() != ROOT_PID) {
            OrganizationEntity parent = this.mapper.selectById(entity.getPid());

            // 上级组织仍存在时回填其名称
            if (parent != null) {
                vo.setParentName(parent.getName());
            }
        }
        return vo;
    }

    /**
     * 删除组织。
     * 核实只读、下级和引用限制后更新上级叶子状态。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void delete(Set<Long> ids) {
        // 没有选中组织时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }

        ensureOrganizationsEditable(ids);

        List<OrganizationEntity> leafList = this.mapper.selectList(new LambdaQueryWrapper<OrganizationEntity>()
                .in(OrganizationEntity::getPid, ids));

        // 组织仍有下级时禁止直接删除
        if (!CollectionUtils.isEmpty(leafList)) {
            String nameStr = leafList.stream()
                    .map(OrganizationEntity::getName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
            CommonCodes.CHILD_EXIST.newException(nameStr);
            return;
        }

        // 存在归属账号的部门不能删除
        if (this.userMapper.countDepartmentAccounts(ids) > 0) {
            SysCodes.RESOURCE_USED.newException();
            return;
        }

        Set<Long> originPids = this.mapper.selectList(new LambdaQueryWrapper<OrganizationEntity>()
                        .select(OrganizationEntity::getPid)
                        .in(OrganizationEntity::getId, ids))
                .stream()
                .map(OrganizationEntity::getPid)
                .filter(pid -> pid != null && pid != ROOT_PID)
                .collect(Collectors.toSet());

        this.mapper.delete(new LambdaQueryWrapper<OrganizationEntity>().in(OrganizationEntity::getId, ids));
        refreshParentLeaf(originPids);
    }

    /**
     * 同级拖拽排序。
     * 按本次排序结果更新相关节点的位置。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void sort(OrganizationSortBo bo) {
        // 排序前必须指定目标组织
        if (bo == null || bo.getId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        OrganizationEntity self = this.mapper.selectById(bo.getId());

        // 目标组织不存在时拒绝调整顺序
        if (self == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(bo.getId());
            return;
        }
        ensureOrganizationEditable(self);

        // 排序位置未发生变化时省略写入
        if (bo.getOldSort() == bo.getNewSort()) {
            return;
        }
        this.mapper.updateSort(bo.getId(), self.getPid(), bo.getOldSort(), bo.getNewSort());
    }

    /**
     * 切换冻结状态，并级联处理子节点。
     * 校验节点是否允许维护，并处理相关下级的可用状态。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void switchFrozen(OrganizationFrozenBo bo) {
        // 缺少目标组织或状态时跳过切换
        if (bo == null || CollectionUtils.isEmpty(bo.getParam()) || bo.getFrozen() == null) {
            return;
        }
        FrozenEnumm target;

        // 将冻结指令转换为组织冻结状态
        if (FrozenEnumm.FROZEN.getCode().equals(bo.getFrozen())) {
            target = FrozenEnumm.FROZEN;
        }
        // 将解冻指令转换为组织可用状态
        else if (FrozenEnumm.UN_FROZEN.getCode().equals(bo.getFrozen())) {
            target = FrozenEnumm.UN_FROZEN;
        } else {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        // 逐个校验选中组织能否切换状态
        for (Long id : bo.getParam()) {
            OrganizationEntity self = this.mapper.selectById(id);

            // 跳过不存在和受只读保护的组织
            if (self == null || self.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }

            // 已处于目标状态的组织无需重复更新
            if (self.getFrozen() == target) {
                continue;
            }

            // 启用下级组织前检查所属上级的状态
            if (target == FrozenEnumm.UN_FROZEN && self.getPid() != null && self.getPid() != ROOT_PID) {
                OrganizationEntity parent = this.mapper.selectById(self.getPid());

                // 父组织被冻结时不单独启用下级
                if (parent != null && parent.getFrozen() == FrozenEnumm.FROZEN) {
                    continue;
                }
            }
            this.mapper.cascadeFrozen(id, self.getPath(), target.getCode());
        }
    }

    /**
     * 构建组织 path。
     * 根节点以自身编号起始，非根节点在父路径下追加编号。
     */
    private String buildPath(long pid, long id, boolean isRoot) {
        // 顶级组织从自身编号开始构建树路径
        if (isRoot) {
            return "/" + id;
        }
        OrganizationEntity parent = this.mapper.selectById(pid);

        // 父级或祖先路径缺失时禁止拼接下级路径
        if (parent == null || parent.getPath() == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(pid);
            return null;
        }
        return parent.getPath() + "/" + id;
    }

    /**
     * 禁止将节点移动到自身或其任一后代节点下。
     * 防止节点迁入自身或自己的后代而形成循环。
     */
    private void assertValidParent(OrganizationEntity origin, long newPid) {
        // 禁止将组织本身设为上级
        if (newPid == origin.getId()) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        // 移动到根层级无需查询父组织
        if (newPid == ROOT_PID) {
            return;
        }
        OrganizationEntity parent = this.mapper.selectById(newPid);

        // 新上级必须是已存在的组织
        if (parent == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(newPid);
            return;
        }
        String originPath = origin.getPath();
        String parentPath = parent.getPath();

        // 禁止将组织移入自身或后代节点以避免成环
        if (originPath != null && parentPath != null
                && (parentPath.equals(originPath) || parentPath.startsWith(originPath + "/"))) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 获取同级下一个排序值。
     * 取同级最大序号并向后追加新节点。
     */
    private double nextSort(long pid) {
        Integer maxSort = this.mapper.listOrder(pid);
        return (maxSort == null ? 0 : maxSort) + 1;
    }

    /**
     * 设置父节点叶子状态。
     * 依据是否新增或迁入下级维护父节点标记。
     */
    private void setParentLeaf(long pid, boolean isleaf) {
        this.mapper.update(null, new LambdaUpdateWrapper<OrganizationEntity>()
                .eq(OrganizationEntity::getId, pid)
                .set(OrganizationEntity::getIsleaf, isleaf));
    }

    /**
     * 刷新父节点叶子状态。
     * 节点迁出或删除后检查上级是否还有其他下级。
     */
    private void refreshParentLeaf(Set<Long> parentIds) {
        // 没有受影响的上级时跳过叶子检查
        if (CollectionUtils.isEmpty(parentIds)) {
            return;
        }

        // 逐个重新统计受影响父组织的下级数量
        for (Long pid : parentIds) {
            Long childCount = this.mapper.selectCount(new LambdaQueryWrapper<OrganizationEntity>()
                    .eq(OrganizationEntity::getPid, pid));

            // 最后一个下级移除后恢复叶子标记
            if (childCount == null || childCount == 0L) {
                setParentLeaf(pid, true);
            }
        }
    }

    /**
     * 核实所有待调整组织。
     * 批量变更前排除只读节点，避免只改动部分记录。
     */
    private void ensureOrganizationsEditable(Set<Long> ids) {
        long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<OrganizationEntity>()
                .in(OrganizationEntity::getId, ids)
                .eq(OrganizationEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 本批包含只读组织时禁止修改
        if (readOnlyCount > 0) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 检查单个组织能否变更。
     * 拒绝对内置只读节点执行维护操作。
     */
    private void ensureOrganizationEditable(OrganizationEntity entity) {
        // 禁止修改只读组织
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 更换父节点时刷新当前节点、子孙节点路径以及新旧父节点叶子状态。
     * 同步新旧上级的叶子状态并重算后代路径。
     */
    private void handleParentChange(OrganizationEntity org, OrganizationEntity origin, boolean isRoot) {
        long orgId = org.getId();
        long newPid = org.getPid();
        long oldPid = origin.getPid();
        String oldPath = origin.getPath();

        String newPath = buildPath(newPid, orgId, isRoot);
        org.setPath(newPath);
        org.setSort(nextSort(newPid));
        this.mapper.updateById(org);

        // 换父级后按旧路径前缀同步更新后代路径
        if (oldPath != null && !oldPath.isEmpty()) {
            this.mapper.refreshPath(oldPath, oldPath.length(), newPath);
        }

        // 原上级仍为实际组织时重新计算叶子状态
        if (oldPid != ROOT_PID) {
            refreshParentLeaf(Set.of(oldPid));
        }

        // 移入实际父组织后将其标记为非叶子
        if (!isRoot) {
            setParentLeaf(newPid, false);
        }
    }
}

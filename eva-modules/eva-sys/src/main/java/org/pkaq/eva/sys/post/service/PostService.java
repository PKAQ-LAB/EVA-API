package org.pkaq.eva.sys.post.service;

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
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.util.TreeHelper;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.post.bo.PostAoeBo;
import org.pkaq.eva.sys.post.bo.PostQueryBo;
import org.pkaq.eva.sys.post.bo.PostSortBo;
import org.pkaq.eva.sys.post.convert.PostConvert;
import org.pkaq.eva.sys.post.entity.PostEntity;
import org.pkaq.eva.sys.post.entity.PostUserEntity;
import org.pkaq.eva.sys.post.mapper.PostMapper;
import org.pkaq.eva.sys.post.mapper.PostUserMapper;
import org.pkaq.eva.sys.post.vo.PostDetailVo;
import org.pkaq.eva.sys.post.vo.PostListVo;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 岗位管理服务。
 * <p>
 * 维护岗位树的增删改查、冻结、同级排序和 path/isleaf 等树形字段。
 *
 * @author dmz
 */
@Service
@RequiredArgsConstructor
public class PostService extends StdService<PostMapper, PostEntity> {
    /** 根节点 pid，与数据库默认值保持一致。 */
    private static final long ROOT_PID = 0L;

    // 岗位模型转换器
    private final PostConvert postConvert;

    // 岗位与用户关联数据访问接口
    private final PostUserMapper postUserMapper;

    // 用户账号及档案数据访问接口
    private final UserMapper userMapper;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 校验同级岗位 code 或名称是否重复。
     * 按输入条件查重，编辑时区分当前节点和其他节点。
     *
     * @return true 表示已存在
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public boolean checkUnique(PostAoeBo bo) {
        // 未提供岗位信息时不执行重复检查
        if (bo == null) {
            return false;
        }
        long pid = bo.getPid() == null ? ROOT_PID : bo.getPid();
        LambdaQueryWrapper<PostEntity> wrapper = new LambdaQueryWrapper<PostEntity>()
                .eq(PostEntity::getPid, pid)
                .and(w -> w
                        .eq(bo.getCode() != null && !bo.getCode().isEmpty(), PostEntity::getCode, bo.getCode())
                        .or()
                        .eq(bo.getTitle() != null && !bo.getTitle().isEmpty(), PostEntity::getTitle, bo.getTitle()));

        // 编辑岗位时排除当前岗位自身
        if (bo.getId() != null && bo.getId() != 0L) {
            wrapper.ne(PostEntity::getId, bo.getId());
        }
        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 查询。
     * 按筛选条件取得当前允许访问的岗位节点。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public Collection<PostListVo> list(PostQueryBo queryBo) {
        List<PostListVo> posts = this.postConvert.entityToListVo(this.mapper.selectPostMapList(queryBo));
        return TreeHelper.buildTree(posts);
    }

    /**
     * 新增或编辑岗位。
     * 区分新增与编辑，处理上级、排序和层级路径。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void edit(PostAoeBo bo) {
        PostEntity post = this.postConvert.aoeBoToEntity(bo);

        // 未指定上级时创建顶级岗位
        if (post.getPid() == null) {
            post.setPid(ROOT_PID);
        }

        Long postId = post.getId();
        long pid = post.getPid();
        boolean isNew = postId == null || postId == 0L;
        boolean isRoot = pid == ROOT_PID;

        // 新增岗位时生成编号并建立上下级路径
        if (isNew) {
            postId = IdWorker.getId();
            post.setId(postId);
            post.setIsleaf(true);
            post.setPath(buildPath(pid, postId, isRoot));
            post.setSort(nextSort(pid));
            this.mapper.insert(post);

            // 新增下级后父岗位不再是叶子
            if (!isRoot) {
                setParentLeaf(pid, false);
            }
            return;
        }

        PostEntity origin = this.mapper.selectById(postId);

        // 待编辑岗位不存在时拒绝保存
        if (origin == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(postId);
            return;
        }
        ensurePostEditable(origin);

        // 上级发生变化时同步更新岗位层级
        if (!Objects.equals(origin.getPid(), pid)) {
            handleParentChange(post, origin, isRoot);
            return;
        }

        post.setPath(origin.getPath());
        post.setSort(origin.getSort());
        this.mapper.updateById(post);
    }

    /**
     * 查询岗位详情。
     * 按编号读取节点并转换为维护视图。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public PostDetailVo get(Long id) {
        PostEntity entity = this.mapper.selectById(id);

        // 岗位不存在时终止详情查询
        if (entity == null) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return null;
        }
        PostDetailVo vo = this.postConvert.entityToDetailVo(entity);

        // 非顶级岗位还需查询上级岗位
        if (entity.getPid() != null && entity.getPid() != ROOT_PID) {
            PostEntity parent = this.mapper.selectById(entity.getPid());

            // 上级存在时回填其岗位名称
            if (parent != null) {
                vo.setParentTitle(parent.getTitle());
            }
        }
        return vo;
    }

    /**
     * 删除岗位，并清理岗位-用户关系。
     * 按编号集合进入树节点删除流程，避免误删其他层级。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void del(Set<Long> ids) {
        // 没有选中岗位时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }

        // 单次删除岗位不得超过一百条
        if (ids.size() > 100) {
            SysCodes.DELETE_LIMIT.newException();
        }
        ensurePostsEditable(ids);

        List<PostEntity> leafList = this.mapper.selectList(new LambdaQueryWrapper<PostEntity>()
                .in(PostEntity::getPid, ids));

        // 存在下级岗位时禁止直接删除
        if (!CollectionUtils.isEmpty(leafList)) {
            String nameStr = leafList.stream()
                    .map(PostEntity::getTitle)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
            CommonCodes.CHILD_EXIST.newException(nameStr);
            return;
        }

        Set<Long> originPids = this.mapper.selectList(new LambdaQueryWrapper<PostEntity>()
                        .select(PostEntity::getPid)
                        .in(PostEntity::getId, ids))
                .stream()
                .map(PostEntity::getPid)
                .filter(pid -> pid != null && pid != ROOT_PID)
                .collect(Collectors.toSet());

        Set<Long> affectedUsers = this.postUserMapper.selectList(new LambdaQueryWrapper<PostUserEntity>()
                        .select(PostUserEntity::getUserId).in(PostUserEntity::getPostId, ids)).stream()
                .map(PostUserEntity::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        this.mapper.delete(new LambdaQueryWrapper<PostEntity>().in(PostEntity::getId, ids));
        this.postUserMapper.delete(new LambdaQueryWrapper<PostUserEntity>().in(PostUserEntity::getPostId, ids));
        refreshParentLeaf(originPids);

        // 岗位删除后更新受影响用户的权限版本
        if (!affectedUsers.isEmpty()) {
            affectedUsers.forEach(this.userMapper::incrementPermVer);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
        }
    }

    /**
     * 同级拖拽排序。
     * 按本次排序结果更新相关节点的位置。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void sort(PostSortBo bo) {
        // 排序前必须指定目标岗位
        if (bo == null || bo.getId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        PostEntity self = this.mapper.selectById(bo.getId());

        // 目标岗位不存在时拒绝调整顺序
        if (self == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(bo.getId());
            return;
        }
        ensurePostEditable(self);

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
    public void switchFrozen(SingleArray<Long> ids) {
        // 未选择岗位时跳过状态切换
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            return;
        }

        // 逐条检查所选岗位是否允许切换状态
        for (Long id : ids.getParam()) {
            PostEntity self = this.mapper.selectById(id);

            // 跳过不存在和受只读保护的岗位
            if (self == null || self.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }
            FrozenEnumm target = self.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN
                    : FrozenEnumm.FROZEN;

            // 启用下级岗位前检查上级是否可用
            if (target == FrozenEnumm.UN_FROZEN && self.getPid() != null && self.getPid() != ROOT_PID) {
                PostEntity parent = this.mapper.selectById(self.getPid());

                // 父岗位被冻结时不单独启用下级
                if (parent != null && parent.getFrozen() == FrozenEnumm.FROZEN) {
                    continue;
                }
            }
            List<Long> affectedUsers = this.postUserMapper.selectCascadeUserIds(id, self.getPath(), target.getCode());
            this.mapper.cascadeFrozen(id, self.getPath(), target.getCode());

            // 岗位状态变更后刷新关联用户的权限版本
            if (!CollectionUtils.isEmpty(affectedUsers)) {
                affectedUsers.stream().filter(Objects::nonNull).distinct()
                        .forEach(this.userMapper::incrementPermVer);
                this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
            }
        }
    }

    /**
     * 构建岗位 path。
     * 根节点以自身编号起始，非根节点在父路径下追加编号。
     */
    private String buildPath(long pid, long id, boolean isRoot) {
        // 顶级岗位从自身编号开始构建树路径
        if (isRoot) {
            return "/" + id;
        }
        PostEntity parent = this.mapper.selectById(pid);

        // 父级或祖先路径缺失时禁止拼接下级路径
        if (parent == null || parent.getPath() == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(pid);
            return null;
        }
        return parent.getPath() + "/" + id;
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
        this.mapper.update(null, new LambdaUpdateWrapper<PostEntity>()
                .eq(PostEntity::getId, pid)
                .set(PostEntity::getIsleaf, isleaf));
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

        // 逐个重新统计受影响父岗位的下级数量
        for (Long pid : parentIds) {
            Long childCount = this.mapper.selectCount(new LambdaQueryWrapper<PostEntity>()
                    .eq(PostEntity::getPid, pid));

            // 最后一个下级移除后恢复叶子标记
            if (childCount == null || childCount == 0L) {
                setParentLeaf(pid, true);
            }
        }
    }

    /**
     * 核实所有待调整岗位。
     * 批量变更前排除只读节点，避免只改动部分记录。
     */
    private void ensurePostsEditable(Set<Long> ids) {
        long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<PostEntity>()
                .in(PostEntity::getId, ids)
                .eq(PostEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 本批包含只读岗位时禁止修改
        if (readOnlyCount > 0) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 检查单个岗位能否变更。
     * 拒绝对内置只读节点执行维护操作。
     */
    private void ensurePostEditable(PostEntity entity) {
        // 禁止修改只读岗位
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 更换父节点时刷新当前节点、子孙节点路径以及新旧父节点叶子状态。
     * 同步新旧上级的叶子状态并重算后代路径。
     */
    private void handleParentChange(PostEntity post, PostEntity origin, boolean isRoot) {
        long postId = post.getId();
        long newPid = post.getPid();
        long oldPid = origin.getPid();
        String oldPath = origin.getPath();

        String newPath = buildPath(newPid, postId, isRoot);
        post.setPath(newPath);
        post.setSort(nextSort(newPid));
        this.mapper.updateById(post);

        // 换父级后按旧路径前缀同步更新后代路径
        if (oldPath != null && !oldPath.isEmpty()) {
            this.mapper.refreshPath(oldPath, oldPath.length(), newPath);
        }

        // 原上级仍为实际岗位时重新计算叶子状态
        if (oldPid != ROOT_PID) {
            refreshParentLeaf(Set.of(oldPid));
        }

        // 移入实际父岗位后将其标记为非叶子
        if (!isRoot) {
            setParentLeaf(newPid, false);
        }
    }
}

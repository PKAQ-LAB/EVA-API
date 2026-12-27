package org.pkaq.eva.sys.post.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.post.entity.PostEntity;
import org.pkaq.eva.sys.post.entity.PostUserEntity;
import org.pkaq.eva.sys.post.mapper.PostMapper;
import org.pkaq.eva.sys.post.mapper.PostUserMapper;
import org.pkaq.eva.sys.user.bo.UserPostBo;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 用户岗位关系服务
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class UserPostRefSerivce {
    /** 系统内置管理员账号编码。 */
    private static final String SYSTEM_ADMIN_CODE = "9999";

    // 岗位与用户关联数据访问接口
    private final PostUserMapper postUserMapper;

    // 岗位数据访问接口
    private final PostMapper postMapper;

    // 用户账号及档案数据访问接口
    private final UserMapper userMapper;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 保存用户岗位关系。
     * 校验账号及岗位资格后同步用户岗位关系。
     *
     * @param bo 用户岗位参数
     */
    @BizLog(operateType = BizLogCodes.EDIT, description = "更新用户岗位关系[{0}]", args = {"param:0.userId"})
    @TenantSchema
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void savePosts(UserPostBo bo) {
        // 维护岗位归属必须指定目标用户
        if (bo == null || bo.getUserId() == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        Long userId = bo.getUserId();
        this.ensureUserExists(userId);

        Set<Long> incoming = this.sanitizeIds(bo.getPostIds());
        this.ensurePostsUsable(incoming);

        Set<Long> existing = this.postUserMapper.selectList(
                        new LambdaQueryWrapper<PostUserEntity>()
                                .select(PostUserEntity::getPostId)
                                .eq(PostUserEntity::getUserId, userId))
                .stream()
                .map(PostUserEntity::getPostId)
                .collect(Collectors.toSet());

        Set<Long> toInsert = new HashSet<>(incoming);
        toInsert.removeAll(existing);
        Set<Long> toDelete = new HashSet<>(existing);
        toDelete.removeAll(incoming);

        // 撤销本次不再保留的用户岗位关系
        if (!toDelete.isEmpty()) {
            this.postUserMapper.delete(new LambdaQueryWrapper<PostUserEntity>()
                    .eq(PostUserEntity::getUserId, userId)
                    .in(PostUserEntity::getPostId, toDelete));
        }

        // 仅在存在新增分配时写入岗位关系
        if (!toInsert.isEmpty()) {
            // 为用户逐项建立新分配的岗位关系
            for (Long postId : toInsert) {
                PostUserEntity ref = new PostUserEntity();
                ref.setUserId(userId);
                ref.setPostId(postId);
                this.postUserMapper.insert(ref);
            }
        }

        // 岗位归属实际变化时更新用户权限版本
        if (!toInsert.isEmpty() || !toDelete.isEmpty()) {
            this.userMapper.incrementPermVer(userId);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
        }
    }

    /**
     * 查询用户拥有的岗位ID。
     * 按用户编号查询岗位关联，供编辑回显。
     *
     * @param userId 用户ID
     * @return 岗位ID列表
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public List<Long> listPostIdsByUserId(Long userId) {
        // 缺少用户编号时不读取岗位归属
        if (userId == null) {
            return Collections.emptyList();
        }
        return this.postUserMapper.selectList(new LambdaQueryWrapper<PostUserEntity>()
                        .select(PostUserEntity::getPostId)
                        .eq(PostUserEntity::getUserId, userId))
                .stream()
                .map(PostUserEntity::getPostId)
                .collect(Collectors.toList());
    }

    /**
     * 核实岗位分配对象。
     * 用户不存在时终止岗位调整。
     */
    private void ensureUserExists(Long userId) {
        UserEntity user = this.userMapper.selectById(userId);

        // 用户不存在时禁止分配岗位
        if (user == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        // 禁止调整内置管理员或只读用户的岗位
        if (user.getFrozen() == FrozenEnumm.READ_ONLY || SYSTEM_ADMIN_CODE.equals(user.getCode())) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 检查选中的岗位。
     * 拒绝不存在或不可分配的岗位。
     */
    private void ensurePostsUsable(Set<Long> postIds) {
        // 清空岗位时没有新增岗位需要核验
        if (postIds.isEmpty()) {
            return;
        }

        List<PostEntity> posts = this.postMapper.selectList(new LambdaQueryWrapper<PostEntity>()
                .select(PostEntity::getId)
                .in(PostEntity::getId, postIds)
                .ne(PostEntity::getFrozen, FrozenEnumm.FROZEN));

        // 岗位未全部匹配时拒绝保存无效分配
        if (posts.size() != postIds.size()) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }
    }

    /**
     * 规范岗位选择。
     * 排除空值和重复编号，避免重复建立关系。
     */
    private Set<Long> sanitizeIds(List<Long> ids) {
        // 没有待处理编号时返回空集合
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptySet();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }
}

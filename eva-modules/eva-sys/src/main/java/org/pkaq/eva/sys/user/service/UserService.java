package org.pkaq.eva.sys.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.account.AccountCreationCommand;
import org.pkaq.eva.account.AccountCreationException;
import org.pkaq.eva.account.IAccountCreation;
import org.pkaq.eva.account.event.UserOfflineEvent.OfflineReason;
import org.pkaq.eva.account.event.UserOfflineEvent;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.mvc.entity.Entity;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.util.PageResult;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.module.convert.ModuleConvert;
import org.pkaq.eva.sys.module.service.ModuleService;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.organization.entity.OrganizationEntity;
import org.pkaq.eva.sys.organization.mapper.OrganizationMapper;
import org.pkaq.eva.sys.post.entity.PostUserEntity;
import org.pkaq.eva.sys.post.mapper.PostUserMapper;
import org.pkaq.eva.sys.post.service.UserPostRefSerivce;
import org.pkaq.eva.sys.role.entity.RoleUserEntity;
import org.pkaq.eva.sys.role.mapper.RoleResourceMapper;
import org.pkaq.eva.sys.role.mapper.RoleUserMapper;
import org.pkaq.eva.sys.role.service.UserRoleRefSerivce;
import org.pkaq.eva.sys.user.bo.RePwdBo;
import org.pkaq.eva.sys.user.bo.UserAoeBo;
import org.pkaq.eva.sys.user.bo.UserCheckBo;
import org.pkaq.eva.sys.user.bo.UserGrantBo;
import org.pkaq.eva.sys.user.bo.UserPostBo;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.bo.UserTenantAdminBo;
import org.pkaq.eva.sys.user.convert.UserConvert;
import org.pkaq.eva.sys.user.entity.AccountProfileEntity;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.pkaq.eva.sys.user.mapper.AccountProfileMapper;
import org.pkaq.eva.sys.user.mapper.UserMapper;
import org.pkaq.eva.sys.user.vo.UserDetailVo;
import org.pkaq.eva.sys.user.vo.UserListVo;
import org.pkaq.eva.sys.user.vo.UserResourceVo;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.pkaq.eva.web.upload.provider.FileProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 用户管理服务
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class UserService extends StdService<UserMapper, UserEntity> implements IUserService {
    /** 系统内置管理员账号编码，前端按 frozen = 9999 展示为灰色不可编辑行。 */
    private static final String SYSTEM_ADMIN_CODE = "9999";

    // 用户角色分配服务
    private final UserRoleRefSerivce userRoleRefSerivce;

    // 用户岗位分配服务
    private final UserPostRefSerivce userPostRefSerivce;

    // 用户头像文件存储接口，仅在修改头像时使用。
    private final Optional<FileProvider> fileProvider;

    // 角色与用户关联数据访问接口
    private final RoleUserMapper roleUserMapper;

    // 岗位与用户关联数据访问接口
    private final PostUserMapper postUserMapper;

    // 组织数据访问接口
    private final OrganizationMapper organizationMapper;

    // 菜单模块管理服务
    private final ModuleService moduleService;

    // 菜单模块模型转换器
    private final ModuleConvert moduleConvert;

    // 业务数据与持久化模型转换器
    private final UserConvert convert;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreSchemaExecutor;

    // 角色与资源授权关系数据访问接口
    private final RoleResourceMapper roleResourceMapper;

    // 账号创建服务
    private final IAccountCreation accountCreation;

    // 账号档案数据访问接口
    private final AccountProfileMapper accountProfileMapper;

    // 与登录校验共用的账号密码编码器
    private final BCryptPasswordEncoder passwordEncoder;

    /**
     * 校验账号合法性。
     * 复用账号创建规则，将格式异常转换为系统业务错误。
     *
     * @param username 用户账号
     */
    public void validateUsername(String username) {
        try {
            accountCreation.validateAccount(username);
        } catch (AccountCreationException exception) {
            throw new BizException(SysCodes.USER_ACCOUNT_ILLEGAL);
        }
    }

    /**
     * 修改当前用户密码。
     * 核实当前身份和原凭据后更新密码，处理旧登录状态。
     *
     * @param rePwdBo 修改密码参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void repwd(RePwdBo rePwdBo) {
        Long uid = UserContext.getUserId();

        UserEntity userEntity = this.mapper.selectById(uid);

        // 用户不存在时无法修改密码
        if (userEntity == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        // 原密码校验失败时拒绝设置新密码
        if (!passwordEncoder.matches(rePwdBo.getOriginPassword(), userEntity.getPassword())) {
            SysCodes.BAD_ORG_PASSWORD.newException();
        }

        IAccountCreation.validatePasswordLength(rePwdBo.getNewPassword());
        UserEntity updateE = new UserEntity();
        updateE.setId(userEntity.getId());
        updateE.setPassword(passwordEncoder.encode(rePwdBo.getNewPassword()));
        updateE.setRevision(rePwdBo.getRevision());
        this.mapper.updateById(updateE);

        this.eventPublisher.publishEvent(new UserOfflineEvent(
                this, UserContext.getTenantId(), uid, OfflineReason.PASSWORD_CHANGED));
    }

    /**
     * 批量删除用户，并同步清理用户-角色、用户-岗位关系。
     * 规范目标集合并检查只读限制，处理关联权限和登录状态。
     *
     * @param param 用户ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void delete(Set<Long> param) {
        Set<Long> userIds = this.sanitizeIds(param);

        // 没有有效用户编号时跳过删除
        if (userIds.isEmpty()) {
            return;
        }
        ensureUsersEditable(userIds);

        this.mapper.deleteByIds(userIds);
        this.roleUserMapper.delete(new LambdaQueryWrapper<RoleUserEntity>().in(RoleUserEntity::getUserId, userIds));
        this.postUserMapper.delete(new LambdaQueryWrapper<PostUserEntity>().in(PostUserEntity::getUserId, userIds));
        this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
        this.eventPublisher.publishEvent(new UserOfflineEvent(
                this, UserContext.getTenantId(), userIds, OfflineReason.USER_DELETED));
    }

    /**
     * 查询用户列表。
     * 限制到指定账号范围并用调用方提供的转换逻辑整理结果。
     *
     * @param queryBo 查询条件
     * @return 用户列表
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public List<UserListVo> listUser(UserQueryBo queryBo) {
        return this.convert.entityToListVo(this.mapper.selectManagedList(queryBo,
                sanitizeListIds(queryBo == null ? null : queryBo.getPostId())));
    }

    /**
     * 查询用户列表。
     * 限制到指定账号范围并用调用方提供的转换逻辑整理结果。
     *
     * @param queryBo 查询条件
     * @param convertFn 转换函数
     * @return 用户列表
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public List<? extends Vo> listUser(UserQueryBo queryBo,
                                       Function<List<? extends Entity>, List<? extends Vo>> convertFn) {
        return convertFn.apply(this.mapper.selectManagedList(queryBo,
                sanitizeListIds(queryBo == null ? null : queryBo.getPostId())));
    }

    /**
     * 分页查询用户列表。
     * 在可见范围内查询账号与档案，转换为管理列表。
     *
     * @param queryBo 查询条件
     * @return 分页数据
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public PageVo<UserListVo> listPage(UserQueryBo queryBo) {
        UserQueryBo safeQuery = queryBo == null ? new UserQueryBo() : queryBo;
        PageResult<UserEntity> pagination = new PageResult<>(safeQuery.getPageNo(), safeQuery.getPageSize());
        return this.mapper.selectManagedPage(pagination, safeQuery, sanitizeListIds(safeQuery.getPostId()))
                .map(this.convert::entityToListVo);
    }

    /**
     * 切换用户冻结状态。
     * 排除只读账号并使本次冻结涉及的有效登录失效。
     *
     * @param ids 用户ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void updateUser(Set<Long> ids) {
        Set<Long> userIds = this.sanitizeIds(ids);

        // 批量更新前必须选中有效用户
        if (userIds.isEmpty()) {
            CommonCodes.NULL_ID.newException();
            return;
        }
        ensureUsersEditable(userIds);

        Set<Long> willBeFrozen = this.mapper.selectList(new LambdaQueryWrapper<UserEntity>()
                        .select(UserEntity::getId)
                        .in(UserEntity::getId, userIds)
                        .eq(UserEntity::getFrozen, FrozenEnumm.UN_FROZEN))
                .stream()
                .map(UserEntity::getId)
                .collect(Collectors.toSet());

        this.mapper.change(userIds);

        // 逐一核对选中用户的状态和可修改范围
        for (Long userId : userIds) {
            this.mapper.incrementPermVer(userId);
        }

        this.eventPublisher.publishEvent(ClientVersionChanges.permissions());

        // 用户即将被冻结时通知其会话下线
        if (!willBeFrozen.isEmpty()) {
            this.eventPublisher.publishEvent(new UserOfflineEvent(
                    this, UserContext.getTenantId(), willBeFrozen, OfflineReason.USER_FROZEN));
        }
    }

    /**
     * 查询用户详情。
     * 读取账号和档案，补齐角色与岗位选择供查看和编辑。
     *
     * @param id 用户ID
     * @return 用户详情
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public UserDetailVo getUser(Long id) {
        UserRoleRefSerivce.UserRolesDetail detail = this.userRoleRefSerivce.readUserRoles(id);
        UserDetailVo vo = this.convert.entityToDetailVo(detail.user());
        vo.setRoleIds(detail.roleIds());
        vo.setAssignedRoles(detail.assignedRoles());
        // 保持在已核实来源的原事务内，避免岗位service的嵌套schema路由再次改变查询来源。
        vo.setPostId(this.postUserMapper.selectList(new LambdaQueryWrapper<PostUserEntity>()
                        .select(PostUserEntity::getPostId).eq(PostUserEntity::getUserId, id))
                .stream().map(PostUserEntity::getPostId).collect(Collectors.toList()));
        return vo;
    }

    /**
     * 新增或编辑用户。
     * 校验唯一性、部门及内置保护，分别处理账号、档案和授权。
     *
     * @param user 用户参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void saveUser(UserAoeBo user) {
        // 目标用户不存在时禁止继续维护
        if (user == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        this.validateUsername(user.getAccount());
        ensureSystemAdminCodeAvailable(user);
        this.ensureUniqueUser(user);
        this.ensureDepartmentUsable(user.getDeptId());

        Long userId = user.getId();
        boolean isInsert = userId == null || userId == 0L;

        // 新增用户前核实租户剩余账号名额
        if (isInsert) {
            this.ensureTenantUserQuota();
            this.ensurePasswordPresent(user.getPassword());
            IAccountCreation.validatePasswordLength(user.getPassword());
            this.storageAvatarThumbnail(user.getAvatar());
        } else {
            UserEntity oldUser = this.mapper.selectById(userId);

            // 原用户不存在时禁止继续编辑
            if (oldUser == null) {
                SysCodes.CANNOT_FIND_USER.newException();
                return;
            }
            ensureUserEditable(oldUser);
            this.handleEditPasswordAndAvatar(user, oldUser);
        }

        UserEntity entity = this.convert.boToEntity(user);

        // 新增用户先创建认证账号再关联业务档案
        if (isInsert) {
            userId = createAccount(entity, user.getPassword());
            user.setId(userId);
            entity.setId(userId);
        } else {
            // 乐观锁或数据范围导致账号更新失败时，不允许单独更新档案及权限版本。
            if (1 != this.mapper.updateById(entity)) {
                throw new IllegalStateException("账号更新失败，请刷新后重试");
            }
            this.mapper.incrementPermVer(userId);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
        }
        saveProfile(entity);

        // 仅在提交角色集合时同步用户授权
        if (user.getRoleIds() != null) {
            UserGrantBo grantBo = new UserGrantBo();
            grantBo.setUserId(userId);
            grantBo.setRoleIds(user.getRoleIds());
            this.userRoleRefSerivce.saveRoles(grantBo);
        }

        // 仅在提交岗位集合时同步用户岗位关系
        if (user.getPostId() != null) {
            UserPostBo postBo = new UserPostBo();
            postBo.setUserId(userId);
            postBo.setPostIds(user.getPostId());
            this.userPostRefSerivce.savePosts(postBo);
        }
    }

    /**
     * 查询用户菜单和资源。
     * 通过账号关联的角色与授权关系确定模块范围。
     *
     * @param uid 用户ID
     * @return 用户资源列表
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public List<UserResourceVo> fetchModuleByUid(Long uid) {
        Collection<ModuleDetailVo> modules;

        // 分库模式先取得用户在当前租户获准的资源
        if (this.evaConfig.getTenant().isSchemaMode()) {
            Set<Long> resourceIds = this.roleResourceMapper.selectResourceIdsByUserId(uid);
            modules = this.coreSchemaExecutor.execute(
                    template -> this.moduleService.fetchModulesByResourceIds(resourceIds));
        } else {
            modules = this.moduleService.fetchUserModules(uid);
        }

        // 用户没有可访问模块时返回空列表
        if (modules == null || modules.isEmpty()) {
            return Collections.emptyList();
        }
        return modules.stream()
                .map(this.moduleConvert::detailToUserResourceVo)
                .collect(Collectors.toList());
    }

    /**
     * 校验账号或编码是否重复。
     * 按登录账号或档案编码查询冲突并区分当前用户。
     *
     * @param user 校验参数
     * @return true 表示重复
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public boolean checkUnique(UserCheckBo user) {
        // 未提供账号和用户编码时无需查重
        if (user == null || (!StringUtils.hasText(user.getAccount()) && !StringUtils.hasText(user.getCode()))) {
            return false;
        }
        return this.mapper.countDuplicate(user.getAccount(), user.getCode(), user.getId()) > 0;
    }

    /**
     * 创建租户管理员。
     * 检查租户部署条件，在目标租户内建立管理账号。
     *
     * @param user 租户管理员参数
     * @deprecated 租户初始化由可信 Schema 预置服务完成；此兼容入口仅支持已路由的 Schema 租户。
     * @see #saveUser(UserAoeBo)
     */
    @Deprecated
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void createTenantAdmin(UserTenantAdminBo user) {
        // 创建租户管理员必须处于租户分库模式
        if (!this.evaConfig.isSaasMode() || !this.evaConfig.getTenant().isSchemaMode()) {
            throw new IllegalStateException("租户管理员创建仅支持 Schema 租户模式");
        }
        this.validateUsername(user.getAccount());

        // 创建租户管理员必须提供初始密码
        if (!StringUtils.hasText(user.getPassword())) {
            SysCodes.BAD_ORG_PASSWORD.newException();
        }
        UserEntity entity = this.convert.boToEntity(user);
        entity.setTenantId(null);
        entity.setName(user.getAccount());
        entity.setCode(user.getAccount());
        entity.setFrozen(FrozenEnumm.READ_ONLY);
        entity.setId(createAccount(entity, user.getPassword()));
        saveProfile(entity);
    }

    /**
     * 阻止用户标识重复。
     * 核验登录账号及档案编码与既有数据是否冲突。
     */
    private void ensureUniqueUser(UserAoeBo user) {
        UserCheckBo checkBo = new UserCheckBo();
        checkBo.setId(user.getId());
        checkBo.setAccount(user.getAccount());
        checkBo.setCode(user.getCode());

        // 账号或用户编码已占用时拒绝保存
        if (this.checkUnique(checkBo)) {
            SysCodes.ACCOUNT_OR_CODE_ALREADY_EXIST.newException();
        }
    }

    /**
     * 保护系统管理员专用编码。
     * 防止普通账号通过维护接口占用内置管理员标识。
     */
    private void ensureSystemAdminCodeAvailable(UserAoeBo user) {
        // 普通用户编码无需检查内置管理员身份
        if (user == null || !SYSTEM_ADMIN_CODE.equals(user.getCode())) {
            return;
        }
        Long userId = user.getId();

        // 新增用户不能占用系统管理员保留编码
        if (userId == null || userId == 0L) {
            SysCodes.READ_ONLY_RECORD.newException();
            return;
        }
        UserEntity oldUser = this.mapper.selectById(userId);

        // 禁止将普通用户改为系统管理员保留编码
        if (oldUser == null || !SYSTEM_ADMIN_CODE.equals(oldUser.getCode())) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 批量核实用户可维护性。
     * 在变更前检查整批对象，拒绝夹带只读账号。
     */
    private void ensureUsersEditable(Set<Long> userIds) {
        // 没有目标用户时跳过用户范围处理
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }
        Long readOnlyCount = this.mapper.countReadOnlyAccounts(userIds);

        // 批量操作前排除受只读保护的用户
        if (readOnlyCount != null && readOnlyCount > 0L) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 检查单个账号是否允许修改。
     * 阻止对缺失或受保护的用户资料执行维护。
     */
    private void ensureUserEditable(UserEntity user) {
        // 目标用户不存在时禁止继续维护
        if (user == null) {
            SysCodes.CANNOT_FIND_USER.newException();
            return;
        }

        // 禁止变更只读用户或内置管理员的受保护信息
        if (user.getFrozen() == FrozenEnumm.READ_ONLY || SYSTEM_ADMIN_CODE.equals(user.getCode())) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 核实所属部门。
     * 未选择部门时跳过，已选择时验证目标组织能否使用。
     */
    private void ensureDepartmentUsable(Long deptId) {
        // 未指定部门时跳过部门可用性检查
        if (deptId == null || deptId == 0L) {
            return;
        }

        OrganizationEntity department = this.organizationMapper.selectById(deptId);

        // 不存在或已冻结的部门不能分配给用户
        if (department == null || FrozenEnumm.FROZEN == department.getFrozen()) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }
    }

    /**
     * 检查租户剩余账号名额。
     * 仅在受租户授权限制的场景核对当前人数及配额。
     */
    private void ensureTenantUserQuota() {
        // 非租户应用无需校验租户账号上限
        if (!this.evaConfig.isSaasMode()) {
            return;
        }

        // 无法确定租户专属库时禁止核算用户配额
        if (!this.evaConfig.getTenant().isSchemaMode()) {
            throw new IllegalStateException("租户模式必须启用 Schema 隔离");
        }
        Long tenantId = UserContext.getTenantId();
        Long userCount = this.mapper.selectCount(new LambdaQueryWrapper<UserEntity>());
        Integer limit = this.coreSchemaExecutor.execute(template -> template.queryForObject(
                "SELECT AUTH_USER_COUNT FROM SYS_TENANT WHERE ID = ? AND COALESCE(DELETED, 0) = 0",
                Integer.class, tenantId));

        // 配额未知或已满时阻止新增账号
        if (limit == null || userCount >= limit) {
            SysCodes.USER_ACCOUNT_LIMIT.newException();
        }
    }

    /**
     * 检查必填登录密码。
     * 没有有效输入时拒绝继续创建或修改凭据。
     */
    private void ensurePasswordPresent(String password) {
        // 需要设置密码时不接受空白密码
        if (!StringUtils.hasText(password)) {
            SysCodes.BAD_ORG_PASSWORD.newException();
        }
    }

    /**
     * 获取头像文件存储接口。
     * 未安装文件组件时拒绝头像写入，避免保存无法访问的文件引用。
     */
    private FileProvider avatarStorage() {
        return fileProvider.orElseThrow(() -> new BizException(CommonCodes.SERVER_ERROR));
    }

    /**
     * 处理编辑时的密码和头像。
     * 比对原资料，仅对实际变更的敏感字段执行更新。
     */
    private void handleEditPasswordAndAvatar(UserAoeBo user, UserEntity oldUser) {
        IAccountCreation.validatePasswordLength(user.getPassword());
        String oldAvatar = oldUser.getAvatar();

        // 原样回传已保存的头像时不访问存储。
        if (!Objects.equals(oldAvatar, user.getAvatar())) {
            // 只有替换或清除原头像时才删除旧文件。
            if (StringUtils.hasText(oldAvatar)) {
                avatarStorage().delFromStorage(oldAvatar);
            }

            storageAvatarThumbnail(user.getAvatar());
        }

        // 仅在用户提交新密码时重新计算密码摘要
        if (StringUtils.hasText(user.getPassword())) {
            user.setPassword(passwordEncoder.encode(user.getPassword()));
        } else {
            user.setPassword(null);
        }
    }

    /**
     * 保存用户头像缩略图。
     * 只处理已提供的头像，调用文件服务生成所需尺寸。
     */
    private void storageAvatarThumbnail(String avatar) {
        // 没有头像时不生成缩略图
        if (!StringUtils.hasText(avatar)) {
            return;
        }

        try {
            avatarStorage().storageWithThumbnail(0.3f, avatar);
        } catch (IOException e) {
            throw new BizException(CommonCodes.SERVER_ERROR);
        }
    }

    /**
     * 规范批量操作的用户编号。
     * 过滤无效值并去重，防止同一账号重复处理。
     */
    private Set<Long> sanitizeIds(Set<Long> ids) {
        // 未提供编号时返回空的去重集合
        if (CollectionUtils.isEmpty(ids)) {
            return new HashSet<>();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 整理用户列表筛选编号。
     * 移除不合法和重复的条件，供批量查询使用。
     */
    private List<Long> sanitizeListIds(List<Long> ids) {
        // 没有候选编号时返回空用户列表
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 管理端与注册统一复用账号校验、唯一性和密码哈希。
     * 组装认证所需的账号、密码和标识，交给账号服务写入。
     */
    private Long createAccount(UserEntity entity, String password) {
        AccountCreationCommand command = new AccountCreationCommand();
        command.setId(entity.getId());
        command.setAccount(entity.getAccount());
        command.setPassword(password);
        command.setAvatar(entity.getAvatar());
        command.setNickName(entity.getNickName());
        command.setTel(entity.getTel());
        command.setEmail(entity.getEmail());
        command.setFrozen(entity.getFrozen());
        command.setSort(entity.getSort());
        command.setRemark(entity.getRemark());
        command.setLastIp(entity.getLastIp());
        command.setLastLogin(entity.getLastLogin());
        try {
            return accountCreation.create(command);
        } catch (AccountCreationException exception) {
            // 根据账号创建失败原因反馈对应的用户维护错误
            switch (exception.getReason()) {
                case INVALID_ACCOUNT -> SysCodes.USER_ACCOUNT_ILLEGAL.newException();
                case MISSING_PASSWORD -> SysCodes.BAD_ORG_PASSWORD.newException();
                case DUPLICATE_ACCOUNT -> SysCodes.ACCOUNT_OR_CODE_ALREADY_EXIST.newException();
            }
            throw exception;
        }
    }

    /**
     * 按账号主键维护可选管理资料，首次管理员编辑可补建档案。
     * 以账号编号关联姓名、组织和联系方式等业务资料。
     */
    private void saveProfile(UserEntity user) {
        AccountProfileEntity profile = new AccountProfileEntity();
        profile.setAccountId(user.getId());
        profile.setCode(user.getCode());
        profile.setName(user.getName());
        profile.setDeptId(user.getDeptId());
        int affectedRows = accountProfileMapper.selectById(user.getId()) == null
                ? accountProfileMapper.insert(profile) : accountProfileMapper.updateById(profile);

        // 档案写入必须恰好影响一条用户记录
        if (1 != affectedRows) {
            // 资料更新同样属于账号事务，失败必须回滚账号变更。
            throw new IllegalStateException("账号档案更新失败，请刷新后重试");
        }
    }
}

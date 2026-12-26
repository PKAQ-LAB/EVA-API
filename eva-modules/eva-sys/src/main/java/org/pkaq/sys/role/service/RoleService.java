package org.pkaq.sys.role.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.constant.AccessConstants;
import org.pkaq.core.context.CurrentUser;
import org.pkaq.core.context.UserContext;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.event.ModuleResourceChangedEvent.ChangeReason;
import org.pkaq.core.event.ModuleResourceChangedEvent;
import org.pkaq.core.mvc.bo.IdCodeBo;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.vo.PageVo;
import org.pkaq.core.mybatis.enums.DataPermissionEnumm;
import org.pkaq.core.mybatis.mvc.service.StdService;
import org.pkaq.core.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.core.mybatis.tenant.TenantSchema;
import org.pkaq.core.mybatis.util.PageResult;
import org.pkaq.core.mybatis.util.TreeHelper;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;
import org.pkaq.sys.SysCodes;
import org.pkaq.sys.module.convert.ModuleConvert;
import org.pkaq.sys.module.entity.ModuleEntity;
import org.pkaq.sys.module.entity.ModuleResources;
import org.pkaq.sys.module.mapper.ModuleMapper;
import org.pkaq.sys.module.vo.ModuleDetailVo;
import org.pkaq.sys.module.vo.ModuleResourcesVo;
import org.pkaq.sys.organization.entity.OrganizationEntity;
import org.pkaq.sys.organization.mapper.OrganizationMapper;
import org.pkaq.sys.post.entity.PostEntity;
import org.pkaq.sys.post.mapper.PostMapper;
import org.pkaq.sys.role.bo.RoleAoeBo;
import org.pkaq.sys.role.bo.RoleQueryBo;
import org.pkaq.sys.role.bo.RoleResourceRefBo;
import org.pkaq.sys.role.bo.RoleUserRefBo;
import org.pkaq.sys.role.convert.RoleConvert;
import org.pkaq.sys.role.entity.RoleEntity;
import org.pkaq.sys.role.entity.RoleResourceEntity;
import org.pkaq.sys.role.entity.RoleUserEntity;
import org.pkaq.sys.role.mapper.RoleMapper;
import org.pkaq.sys.role.mapper.RoleResourceMapper;
import org.pkaq.sys.role.mapper.RoleUserMapper;
import org.pkaq.sys.role.vo.RoleDetailVo;
import org.pkaq.sys.role.vo.RoleGrantedModuleVo;
import org.pkaq.sys.role.vo.RoleGrantedUserVo;
import org.pkaq.sys.tenant.mapper.TenantResourceMapper;
import org.pkaq.sys.user.bo.UserQueryBo;
import org.pkaq.sys.user.convert.UserConvert;
import org.pkaq.sys.user.entity.UserEntity;
import org.pkaq.sys.user.mapper.UserMapper;
import org.pkaq.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class RoleService extends StdService<RoleMapper, RoleEntity> implements IRoleService {
    // 组织数据访问接口
    private final OrganizationMapper organizationMapper;

    // 角色与资源授权关系数据访问接口
    private final RoleResourceMapper roleResourceMapper;

    // 角色与用户关联数据访问接口
    private final RoleUserMapper roleUserMapper;

    // 菜单模块数据访问接口
    private final ModuleMapper moduleMapper;

    // 用户账号及档案数据访问接口
    private final UserMapper userMapper;

    // 租户授权资源数据访问接口
    private final TenantResourceMapper tenantResourceMapper;

    // 用户模型转换器
    private final UserConvert userConvert;

    // 角色模型转换器
    private final RoleConvert roleConvert;

    // 菜单模块模型转换器
    private final ModuleConvert moduleConvert;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreSchemaExecutor;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 岗位数据访问接口
    private final PostMapper postMapper;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    /**
     * 根据ID查询角色详情。
     * 查找目标记录并还原已配置的数据范围。
     *
     * @param id 角色ID
     * @return 角色详情
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleDetailVo getRole(Long id) {
        CommonCodes.NULL_ID.assertNotNull(id);
        RoleEntity entity = this.mapper.selectById(id);

        // 角色不存在时终止详情查询
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        return this.roleConvert.toVo(entity);
    }

    /**
     * 分页查询角色列表，角色名称和角色编码使用模糊查询。
     * 按查询条件读取当前页并转换角色列表字段。
     *
     * @param page 查询条件
     * @return 角色分页列表
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public PageVo listPage(RoleQueryBo page) {
        // 分页查询角色必须提供分页条件
        if (page == null) {
            CommonCodes.PARAM_ERROR.newException();
            return null;
        }
        LambdaQueryWrapper<RoleEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(hasText(page.getName()), RoleEntity::getName,
                page.getName() == null ? null : page.getName().trim());
        wrapper.like(hasText(page.getCode()), RoleEntity::getCode,
                page.getCode() == null ? null : page.getCode().trim().toUpperCase());
        wrapper.orderByDesc(RoleEntity::getUtcModify);

        PageResult<RoleEntity> pagination = new PageResult<>(page.getPageNo(), page.getPageSize());
        return this.mapper.selectPage(pagination, wrapper).map(this.roleConvert::toVo);
    }

    /**
     * 批量删除角色，同步清理角色-用户、角色-资源关系，并刷新受影响用户权限版本号。
     * 检查只读限制，处理相关授权关系和受影响用户。
     *
     * @param ids 角色ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void delete(Set<Long> ids) {
        // 没有选中角色时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }
        Set<Long> roleIds = sanitizeIds(ids);

        // 没有目标角色时跳过本次角色维护
        if (CollectionUtils.isEmpty(roleIds)) {
            return;
        }
        ensureRolesEditable(roleIds);

        Set<Long> affectedUsers = fetchUsersByRoleIds(roleIds);
        this.roleUserMapper.delete(new LambdaQueryWrapper<RoleUserEntity>().in(RoleUserEntity::getRoleId, roleIds));
        this.roleResourceMapper.delete(new LambdaQueryWrapper<RoleResourceEntity>().in(RoleResourceEntity::getRoleId, roleIds));
        this.mapper.deleteByIds(roleIds);

        this.eventPublisher.publishEvent(new ModuleResourceChangedEvent(this, roleIds, ChangeReason.ROLE_RESOURCE_CHANGED));
        incrementPermVer(affectedUsers);
    }

    /**
     * 新增或编辑角色。
     * 检查名称、编码冲突和数据范围，再写入新增或编辑结果。
     *
     * @param bo 角色保存参数
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void editUniqueCode(RoleAoeBo bo) {
        // 维护角色必须同时提供名称和编码
        if (bo == null || !hasText(bo.getCode()) || !hasText(bo.getName())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        RoleEntity origin = bo.getId() != null && bo.getId() != 0L ? ensureRoleEditable(bo.getId()) : null;
        boolean scopeOmitted = bo.getDataScope() == null;
        boolean dataPermissionEnabled = evaConfig.getDataPermission().isEnable();

        // 开启数据权限时校验角色的范围配置
        if (dataPermissionEnabled) {
            validateDataScope(bo, origin);
        } else {
            // 关闭时不解析客户端关联或历史CSV，避免隐藏配置影响普通资料保存。
            bo.setDataScope("0000");
            bo.setDataOrgIds("");
            bo.setDataPostIds(origin == null ? List.of() : null);
        }
        IdCodeBo codeCheck = new IdCodeBo();
        codeCheck.setId(bo.getId());
        codeCheck.setCode(bo.getCode());

        // 角色编码或名称冲突时拒绝保存
        if (this.isUnique(codeCheck) || isDuplicateName(bo)) {
            CommonCodes.DUPLICATE_CODE_ERROR.newException();
            return;
        }
        RoleEntity entity = this.roleConvert.fromBo(bo);

        // 关闭数据权限时保留原范围，新角色默认全部数据
        if (!dataPermissionEnabled) {
            entity.setDataScope(origin == null ? "0000" : origin.getDataScope());
            entity.setDataOrgIds(origin == null ? "" : origin.getDataOrgIds());
            entity.setDataPostIds(origin == null ? "" : origin.getDataPostIds());
        }

        // 编辑时保留角色原有的冻结状态
        if (origin != null) {
            // 普通编辑保留可信原状态，冻结切换仍由专用操作处理。
            entity.setFrozen(origin.getFrozen());

            // 未提交数据范围时保留已有岗位配置
            if (scopeOmitted) {
                entity.setDataPostIds(origin.getDataPostIds());
            }
        }
        this.mapper.insertOrUpdate(entity);

        // 编辑角色后刷新已关联用户的权限版本
        if (bo.getId() != null && bo.getId() != 0L) {
            incrementPermVer(fetchUsersByRoleIds(Set.of(bo.getId())));
        }
    }

    /**
     * 切换角色冻结状态，并刷新受影响用户权限版本号。
     * 阻止更改只读角色，并刷新相关用户的权限版本。
     *
     * @param ids 角色ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void switchFrozen(SingleArray<Long> ids) {
        // 切换角色状态前必须提供目标角色
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        Set<Long> roleIds = sanitizeIds(ids.getParam());
        Set<Long> affectedUsers = fetchUsersByRoleIds(roleIds);

        // 逐个核验并更新已选角色的冻结状态
        for (Long roleId : roleIds) {
            RoleEntity role = this.mapper.selectById(roleId);

            // 跳过不存在或只读的角色
            if (role == null || role.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }
            FrozenEnumm target = role.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN
                    : FrozenEnumm.FROZEN;
            this.mapper.update(null, new LambdaUpdateWrapper<RoleEntity>()
                    .eq(RoleEntity::getId, roleId)
                    .set(RoleEntity::getFrozen, target));
        }
        incrementPermVer(affectedUsers);
    }

    /**
     * 校验角色编码是否已存在。
     * 排除当前角色后比较同名或同编码记录。
     *
     * @param idCodeBo 编码校验参数
     * @return true 表示已存在
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public boolean isUnique(IdCodeBo idCodeBo) {
        // 缺少角色编码时不执行重复检查
        if (idCodeBo == null || idCodeBo.getCode() == null) {
            return false;
        }
        String code = idCodeBo.getCode().trim();

        // 判重前先补齐角色编码的标准前缀
        if (!code.toUpperCase().startsWith(AccessConstants.AUTH_PREFIX)) {
            code = AccessConstants.AUTH_PREFIX + code;
        }
        code = code.toUpperCase();

        var wrapper = Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getCode, code)
                .ne(idCodeBo.getId() != null && idCodeBo.getId() != 0L, RoleEntity::getId, idCodeBo.getId());

        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 获取角色可授权的模块资源树，并标记当前角色已授权资源。
     * 在允许分配的模块资源范围内标识该角色已有授权。
     *
     * @param roleModule 角色授权查询参数
     * @return 角色授权模块资源
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleGrantedModuleVo fetchResource(RoleResourceRefBo roleModule) {
        // 读取授权资源必须指定角色
        if (roleModule == null || roleModule.getRoleId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return null;
        }
        Long roleId = roleModule.getRoleId();
        ensureRoleExists(roleId);

        // 分库模式按租户授权边界加载资源
        if (this.evaConfig.getTenant().isSchemaMode()) {
            return fetchSchemaModeResources(roleId);
        }

        Long curUid = UserContext.getUserId();
        Map<Long, ModuleEntity> moduleEntities = this.moduleMapper.listGrantedModules(curUid);
        Map<Long, ModuleDetailVo> moduleMap = this.moduleConvert
                .entityToDetailVo(new java.util.ArrayList<>(moduleEntities.values()))
                .stream()
                .collect(Collectors.toMap(ModuleDetailVo::getId, item -> item,
                        (left, right) -> left, LinkedHashMap::new));
        Map<Long, ModuleDetailVo> grantedModuleMap = moduleMap == null ? new LinkedHashMap<>() : moduleMap;
        List<ModuleResourcesVo> resources = this.moduleConvert.resourceEntityToVo(
                this.roleResourceMapper.listGrantedResource(roleId));
        Map<Long, List<ModuleResourcesVo>> resourceMap = resources.stream()
                .collect(Collectors.groupingBy(ModuleResourcesVo::getMainId, LinkedHashMap::new, Collectors.toList()));

        Set<Long> moduleChecked = new HashSet<>();
        resourceMap.forEach((moduleId, moduleResources) -> {
            ModuleDetailVo module = grantedModuleMap.get(moduleId);

            // 将资源列表挂载到已加载的对应模块
            if (module != null) {
                module.setResources(moduleResources);

                // 模块下任一资源已授权时标记模块为选中
                if (moduleResources.stream().anyMatch(this::isCheckedResource)) {
                    moduleChecked.add(moduleId);
                }
            }
        });

        return this.roleConvert.toGrantedModuleVo(TreeHelper.buildTree(grantedModuleMap.values()), moduleChecked);
    }

    /**
     * 保存角色-资源关系，采用 diff 模式避免无意义删除插入。
     * 核验资源范围并更新关联，使受影响用户的旧权限失效。
     *
     * @param role 角色资源授权参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void grantResource(RoleResourceRefBo role) {
        // 保存资源授权前必须指定目标角色
        if (role == null || role.getRoleId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        Long roleId = role.getRoleId();
        ensureRoleEditable(roleId);

        Set<Long> existing = this.roleResourceMapper.selectList(
                        new LambdaQueryWrapper<RoleResourceEntity>().eq(RoleResourceEntity::getRoleId, roleId))
                .stream()
                .map(RoleResourceEntity::getResourceId)
                .collect(Collectors.toSet());

        Set<Long> incoming = sanitizeIds(role.getResourceId());

        // 分库授权不得超出平台分配给租户的资源范围
        if (this.evaConfig.getTenant().isSchemaMode()) {
            ensureSchemaResourcesAuthorized(incoming);
        } else {
            ensureResourcesValid(incoming);
            ensureTenantResourcesAuthorized(incoming);
        }

        Set<Long> toInsert = new HashSet<>(incoming);
        toInsert.removeAll(existing);
        Set<Long> toDelete = new HashSet<>(existing);
        toDelete.removeAll(incoming);

        // 移除本次取消勾选的角色资源关系
        if (!toDelete.isEmpty()) {
            this.roleResourceMapper.delete(new LambdaQueryWrapper<RoleResourceEntity>()
                    .eq(RoleResourceEntity::getRoleId, roleId)
                    .in(RoleResourceEntity::getResourceId, toDelete));
        }

        // 仅为新增授权建立资源关联
        if (!toInsert.isEmpty()) {
            // 逐个关联新选中的角色资源
            for (Long resourceId : toInsert) {
                RoleResourceEntity ref = new RoleResourceEntity();
                ref.setRoleId(roleId);
                ref.setResourceId(resourceId);
                this.roleResourceMapper.insert(ref);
            }
        }

        // 角色资源关系实际变化时发布授权变更事件
        if (!toDelete.isEmpty() || !toInsert.isEmpty()) {
            this.eventPublisher.publishEvent(new ModuleResourceChangedEvent(this, roleId, ChangeReason.ROLE_RESOURCE_CHANGED));
            incrementPermVer(fetchUsersByRoleIds(Set.of(roleId)));
        }
    }

    /**
     * 获取角色绑定用户列表。
     * 按角色和当前可见范围读取关联用户。
     *
     * @param roleId 角色ID
     * @param deptId 部门ID
     * @return 角色授权用户
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleGrantedUserVo listUser(Long roleId, Long deptId) {
        // 查询角色成员必须提供角色编号
        if (roleId == null) {
            CommonCodes.PARAM_ERROR.newException();
            return null;
        }
        ensureRoleExists(roleId);

        UserQueryBo query = new UserQueryBo();
        query.setDeptId(deptId);
        query.setFrozen(0);
        List<UserEntity> users = this.userMapper.selectManagedList(query, Collections.emptyList());
        Set<Long> visibleUserIds = users.stream().map(UserEntity::getId).collect(Collectors.toSet());

        LambdaQueryWrapper<RoleUserEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoleUserEntity::getRoleId, roleId);
        wrapper.select(RoleUserEntity::getUserId);

        Set<Long> checkedUser = this.roleUserMapper.selectObjs(wrapper)
                .stream()
                .map(o -> (Long) o)
                .filter(visibleUserIds::contains)
                .collect(Collectors.toSet());

        return this.roleConvert.toGrantedUserVo(this.userConvert.entityToSimpleVo(users), checkedUser);
    }

    /**
     * 保存角色-用户关系，采用 diff 模式避免无意义删除插入。
     * 核对目标用户和角色资格，更新授权关系与权限版本。
     *
     * @param role 角色用户授权参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void grantUser(RoleUserRefBo role) {
        // 保存角色成员时必须指定目标角色
        if (role == null || role.getRoleId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        Long roleId = role.getRoleId();
        ensureRoleEditable(roleId);

        Set<Long> oldUsers = fetchUsersByRoleIds(Set.of(roleId));
        Set<Long> incoming = sanitizeIds(role.getUserId());
        ensureUsersValid(incoming);

        // 只允许撤销当前数据权限范围内的用户，范围外既有授权必须保持不变。
        Set<Long> visibleOldUsers = fetchVisibleUserIds(oldUsers);

        Set<Long> toInsert = new HashSet<>(incoming);
        toInsert.removeAll(oldUsers);
        Set<Long> toDelete = new HashSet<>(visibleOldUsers);
        toDelete.removeAll(incoming);

        Set<Long> affectedUsers = new HashSet<>(toDelete);
        affectedUsers.addAll(toInsert);

        // 仅移除本次取消的角色成员关系
        if (!toDelete.isEmpty()) {
            this.roleUserMapper.delete(new LambdaQueryWrapper<RoleUserEntity>()
                    .eq(RoleUserEntity::getRoleId, roleId)
                    .in(RoleUserEntity::getUserId, toDelete));
        }

        // 仅为新选中的用户创建角色成员关系
        if (!toInsert.isEmpty()) {
            // 逐个将新成员加入目标角色
            for (Long userId : toInsert) {
                RoleUserEntity ref = new RoleUserEntity();
                ref.setRoleId(roleId);
                ref.setUserId(userId);
                this.roleUserMapper.insert(ref);
            }
        }

        // 成员有增减时刷新受影响用户的权限版本
        if (!toDelete.isEmpty() || !toInsert.isEmpty()) {
            incrementPermVer(affectedUsers);
        }
    }

    /**
     * 核实角色存在。
     * 目标角色不存在时阻止继续操作授权关系。
     */
    private void ensureRoleExists(Long roleId) {
        // 授权目标必须是已存在的角色
        if (roleId == null || this.mapper.selectById(roleId) == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(roleId);
        }
    }

    /**
     * 检查角色能否变更。
     * 阻止写入内置只读角色。
     */
    private RoleEntity ensureRoleEditable(Long roleId) {
        RoleEntity role = this.mapper.selectById(roleId);

        // 角色不存在时不得继续变更授权
        if (role == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(roleId);
            return null;
        }

        // 禁止修改只读角色的配置和授权
        if (role.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
        return role;
    }

    /**
     * 校验角色数据范围。
     * 保留未提交的原设置，按所选范围核实部门或岗位参数。
     */
    private void validateDataScope(RoleAoeBo bo, RoleEntity origin) {
        // 未提交数据范围时继承角色原有配置
        if (origin != null && bo.getDataScope() == null) {
            // 未提交范围表示未修改，连同原组织关联保留，不能通过默认值扩大权限。
            bo.setDataScope(origin.getDataScope());
            bo.setDataOrgIds(origin.getDataOrgIds());
            bo.setDataPostIds(storedPostIds(origin.getDataPostIds()));

            // 原范围不涉及指定岗位时无需重新核验岗位
            if (!"0006".equals(origin.getDataScope())) {
                return;
            }
        }
        DataPermissionEnumm scope = DataPermissionEnumm.getByCode(bo.getDataScope());

        // 拒绝未知范围及尚未支持的岗位范围编码
        if (scope == null || Set.of("0004", "0005").contains(bo.getDataScope())) {
            CommonCodes.PARAM_ERROR.newException();
        }
        validatePostScope(bo, origin);

        // 保留指定部门模式下原有的部门选择
        if (origin != null && "0003".equals(bo.getDataScope())
                && bo.getDataScope().equals(origin.getDataScope()) && bo.getDataOrgIds() == null) {
            bo.setDataOrgIds(origin.getDataOrgIds());
        }
        Set<Long> orgIds = new HashSet<>();

        // 仅在提供部门编号列表时解析授权范围
        if (hasText(bo.getDataOrgIds())) {
            try {
                // 逐项解析指定部门的编号并保留空项用于校验
                for (String value : bo.getDataOrgIds().split(",", -1)) {
                    // 拒绝包含非数字内容的部门编号
                    if (!value.trim().matches("[0-9]+")) {
                        throw new IllegalArgumentException();
                    }
                    long orgId = Long.parseLong(value.trim());

                    // 部门编号必须为正整数
                    if (orgId <= 0L) {
                        throw new IllegalArgumentException();
                    }

                    // 单体模式拒绝重复提交同一部门
                    if (!orgIds.add(orgId) && this.evaConfig.isStandaloneMode()) {
                        CommonCodes.PARAM_ERROR.newException();
                    }
                }
            } catch (IllegalArgumentException exception) {
                CommonCodes.PARAM_ERROR.newException();
            }
        }

        // 指定部门范围至少选择一个部门
        if ("0003".equals(bo.getDataScope()) && orgIds.isEmpty()) {
            CommonCodes.PARAM_ERROR.newException();
        }

        // 保存前核验所有指定部门的可见性
        if (!orgIds.isEmpty()) {
            // 当前部署模式不能确定部门归属时拒绝授权
            if (!this.evaConfig.isStandaloneMode() && !this.evaConfig.isPlatformMode()
                    && !this.evaConfig.isSaasMode()) {
                CommonCodes.PERMISSION_DENY.newException();
            }
            LambdaQueryWrapper<OrganizationEntity> query = new LambdaQueryWrapper<OrganizationEntity>()
                    .select(OrganizationEntity::getId).in(OrganizationEntity::getId, orgIds);

            // 单体模式下先核对组织表的实际来源
            if (this.evaConfig.isStandaloneMode()) {
                requireStandaloneOrgSource();
                query.and(ownership -> ownership.isNull(OrganizationEntity::getTenantId)
                        .or().eq(OrganizationEntity::getTenantId, 0L));
            } else {
                query.eq(OrganizationEntity::getTenantId, UserContext.getTenantId());
            }
            Set<Long> visibleIds = this.organizationMapper.selectList(query)
                    .stream().map(OrganizationEntity::getId).collect(Collectors.toSet());

            // 所有选中的部门都必须在当前身份的可见范围内
            if (!visibleIds.equals(orgIds)) {
                CommonCodes.PARAM_ERROR.newException();
            }
        }
    }

    /**
     * 历史岗位配置整体解析，不过滤非法片段后继续授权。
     * 按角色实际保存的岗位编码串获取可用编号。
     */
    private List<Long> storedPostIds(String csv) {
        // 未保存岗位范围时返回空列表
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        try {
            // 已有岗位列表格式错误时禁止继续授权
            if (!csv.matches("[1-9][0-9]*(,[1-9][0-9]*)*")) {
                CommonCodes.PARAM_ERROR.newException();
            }
            return java.util.Arrays.stream(csv.split(",")).map(Long::valueOf).toList();
        } catch (NumberFormatException exception) {
            CommonCodes.PARAM_ERROR.newException();
            return List.of();
        }
    }

    /**
     * 所选岗位全量验证通过后才允许角色写入，不把坏ID静默过滤。
     * 仅允许指定岗位范围携带选择，并核实岗位均有效。
     */
    private void validatePostScope(RoleAoeBo bo, RoleEntity origin) {
        // 非指定岗位范围不接受额外的岗位选择
        if (!"0006".equals(bo.getDataScope())) {
            // 拒绝将岗位编号写入其他数据范围
            if (bo.getDataPostIds() != null && !bo.getDataPostIds().isEmpty()) {
                CommonCodes.PARAM_ERROR.newException();
            }
            bo.setDataPostIds(List.of());
            return;
        }

        // 指定岗位与指定部门不能同时配置
        if (hasText(bo.getDataOrgIds())) {
            CommonCodes.PARAM_ERROR.newException();
        }
        bo.setDataOrgIds("");

        // 编辑既有岗位范围且未提交选项时沿用原有岗位
        if (bo.getDataPostIds() == null && origin != null && "0006".equals(origin.getDataScope())) {
            bo.setDataPostIds(storedPostIds(origin.getDataPostIds()));
        }
        List<Long> ids = bo.getDataPostIds();

        // 指定岗位必须提交合法且不重复的岗位编号
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id <= 0L)
                || new HashSet<>(ids).size() != ids.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
        String schema = this.evaConfig.getTenant().isSchemaMode()
                ? TenantContext.schemaName() : this.evaConfig.getTenant().getStandaloneSchema();
        CurrentUser user = UserContext.currentOrNull();

        // 无法核实登录身份或岗位来源时拒绝配置
        if (user == null || user.getUserId() <= 0L || schema == null
                || !schema.matches("[a-z_][a-z0-9_]{0,62}")
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || this.jdbcTemplate.getDataSource() == null
                || !TransactionSynchronizationManager.hasResource(this.jdbcTemplate.getDataSource())) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 分库模式先核验角色与岗位所属租户
        if (this.evaConfig.getTenant().isSchemaMode()) {
            // 岗位范围只能在当前业务租户内维护
            if (user.getTenantId() <= 0L || !Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        }
        // 单体岗位配置不得带入其他租户的路由
        else if (!this.evaConfig.isStandaloneMode() || this.evaConfig.getTenant().isEnable()
                || user.getTenantId() != 0L) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        // 同一已绑定事务核真实表来源，禁止私有缺表时search_path回落。
        Map<String, Object> source = this.jdbcTemplate.queryForMap("""
                SELECT current_schema() AS source,
                    (SELECT n.nspname FROM pg_catalog.pg_class c
                     JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
                     WHERE c.oid=pg_catalog.to_regclass('sys_post')) AS post_source
                """);

        // 岗位表必须实际属于目标库，禁止跨库回退
        if (!schema.equals(source.get("source")) || !schema.equals(source.get("post_source"))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        LambdaQueryWrapper<PostEntity> query = new LambdaQueryWrapper<PostEntity>()
                .select(PostEntity::getId).in(PostEntity::getId, ids)
                .in(PostEntity::getFrozen, FrozenEnumm.UN_FROZEN, FrozenEnumm.READ_ONLY);

        // 单体查询仅允许无租户归属或零租户的岗位
        if (!this.evaConfig.getTenant().isSchemaMode()) {
            query.and(owner -> owner.isNull(PostEntity::getTenantId).or().eq(PostEntity::getTenantId, 0L));
        }
        Set<Long> actual = this.postMapper.selectList(query).stream().map(PostEntity::getId)
                .collect(Collectors.toSet());

        // 选择的岗位必须全部存在且满足可用条件
        if (!actual.equals(new HashSet<>(ids))) {
            CommonCodes.PARAM_ERROR.newException();
        }
        bo.setDataPostIds(ids.stream().sorted().toList());
    }

    /**
     * 仅在同一可信事务和唯一组织表来源已核实后兼容单体历史NULL归属。
     * 确保部门范围校验使用当前单体模式内的组织表。
     */
    private void requireStandaloneOrgSource() {
        CurrentUser user = UserContext.currentOrNull();
        String schema = this.evaConfig.getTenant().getStandaloneSchema();

        // 单体部门校验不得在租户隔离开启时执行
        if (this.evaConfig.getTenant().isEnable() || this.evaConfig.getTenant().isSchemaMode()
                || user == null || user.getUserId() <= 0L || user.getTenantId() != 0L
                || schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        Long tenant = TenantContext.tenantId();
        String boundSchema = TenantContext.schemaName();

        // 拒绝与单体组织库不符的外部路由
        if ((tenant != null || boundSchema != null)
                && (!Long.valueOf(0L).equals(tenant) || !schema.equals(boundSchema))) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 组织来源核验依赖活动事务和可用的数据库连接
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || this.jdbcTemplate.getDataSource() == null
                || !TransactionSynchronizationManager.hasResource(this.jdbcTemplate.getDataSource())) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        // current_schema正确仍可能从search_path回退到第三schema的同名表，必须同时核关系namespace。
        Map<String, Object> source = this.jdbcTemplate.queryForMap("""
                SELECT pg_catalog.current_schema() AS current_schema_name,
                    (SELECT n.nspname FROM pg_catalog.pg_class c
                        JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                        WHERE c.oid = pg_catalog.to_regclass(?)) AS organization_schema_name
                """, "sys_organization");

        // 组织表不属于当前业务库时拒绝部门授权
        if (!schema.equals(source.get("current_schema_name"))
                || !schema.equals(source.get("organization_schema_name"))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 批量保护只读角色。
     * 逐项检查本次变更包含的角色，避免部分写入。
     */
    private void ensureRolesEditable(Set<Long> roleIds) {
        // 没有目标角色时跳过本次角色维护
        if (CollectionUtils.isEmpty(roleIds)) {
            return;
        }
        Long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                .in(RoleEntity::getId, roleIds)
                .eq(RoleEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 批量操作前排除受只读保护的角色
        if (readOnlyCount != null && readOnlyCount > 0L) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 核对资源有效性。
     * 比对提交编号与实际有效资源集合，拒绝无效引用。
     */
    private void ensureResourcesValid(Set<Long> resourceIds) {
        // 清空资源时无需核验新资源编号
        if (CollectionUtils.isEmpty(resourceIds)) {
            return;
        }
        Set<Long> validIds = this.roleResourceMapper.selectValidResourceIds(resourceIds);

        // 存在无效资源时拒绝本次角色授权
        if (validIds == null || validIds.size() != resourceIds.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 检查租户可分配资源。
     * 禁止角色获得超出该租户授权上限的资源。
     */
    private void ensureTenantResourcesAuthorized(Set<Long> resourceIds) {
        // 清空资源时无需核验新资源编号
        if (CollectionUtils.isEmpty(resourceIds)) {
            return;
        }
        long tenantId = UserContext.getTenantId();

        // 非业务租户无需核验租户资源配额
        if (tenantId <= 0L) {
            return;
        }
        Set<Long> authorizedIds = this.tenantResourceMapper.selectAuthorizedResourceIds(tenantId);

        // 角色所选资源不得超出租户获准范围
        if (authorizedIds == null || !authorizedIds.containsAll(resourceIds)) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 核实待授权用户。
     * 确保每个用户都存在且在操作人可见范围内。
     */
    private void ensureUsersValid(Set<Long> userIds) {
        // 没有目标用户时跳过用户范围处理
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }
        Set<Long> validIds = this.userMapper.selectList(new LambdaQueryWrapper<UserEntity>()
                        .select(UserEntity::getId)
                        .in(UserEntity::getId, userIds)
                        .eq(UserEntity::getFrozen, FrozenEnumm.UN_FROZEN))
                .stream()
                .map(UserEntity::getId)
                .collect(Collectors.toSet());

        // 任一目标用户无效时拒绝整批分配
        if (validIds.size() != userIds.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 获取模式隔离下的授权视图。
     * 先读取平台允许的选项，再合并本租户角色已选资源。
     */
    private RoleGrantedModuleVo fetchSchemaModeResources(Long roleId) {
        Set<Long> selectedIds = this.roleResourceMapper.selectList(
                        new LambdaQueryWrapper<RoleResourceEntity>()
                                .select(RoleResourceEntity::getResourceId)
                                .eq(RoleResourceEntity::getRoleId, roleId))
                .stream()
                .map(RoleResourceEntity::getResourceId)
                .collect(Collectors.toSet());
        long tenantId = UserContext.getTenantId();
        CoreGrantOptions options = this.coreSchemaExecutor.execute(jdbcTemplate -> {
            Set<Long> authorizedIds = safeSet(this.tenantResourceMapper.selectAuthorizedResourceIds(tenantId));
            List<ModuleResources> resources = authorizedIds.isEmpty()
                    ? List.of()
                    : this.roleResourceMapper.selectResourcesByIds(authorizedIds);
            List<ModuleEntity> modules = resources.isEmpty()
                    ? List.of()
                    : this.moduleMapper.selectList(new LambdaQueryWrapper<ModuleEntity>()
                            .eq(ModuleEntity::getFrozen, FrozenEnumm.UN_FROZEN));
            return new CoreGrantOptions(modules, resources, authorizedIds);
        });

        Set<Long> effectiveSelectedIds = new HashSet<>(selectedIds);
        effectiveSelectedIds.retainAll(options.authorizedIds);
        options.resources.forEach(resource -> resource.setChecked(
                effectiveSelectedIds.contains(resource.getId()) ? 1 : 0));
        return buildGrantedModuleVo(options.modules, options.resources);
    }

    /**
     * 整理角色模块授权节点。
     * 组合模块定义、可选资源和当前选中状态。
     */
    private RoleGrantedModuleVo buildGrantedModuleVo(List<ModuleEntity> modules, List<ModuleResources> resources) {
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
        Map<Long, ModuleDetailVo> moduleMap = this.moduleConvert.entityToDetailVo(modules.stream()
                        .filter(module -> visibleModuleIds.contains(module.getId()))
                        .collect(Collectors.toList()))
                .stream()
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
     * 校验隔离模式授权边界。
     * 将拟授资源与平台向当前租户开放的集合进行比对。
     */
    private void ensureSchemaResourcesAuthorized(Set<Long> resourceIds) {
        // 清空资源时无需核验新资源编号
        if (CollectionUtils.isEmpty(resourceIds)) {
            return;
        }
        long tenantId = UserContext.getTenantId();
        this.coreSchemaExecutor.execute(jdbcTemplate -> {
            Set<Long> authorizedIds = safeSet(this.tenantResourceMapper.selectAuthorizedResourceIds(tenantId));

            // 分库角色授权不能超出租户资源集合
            if (!authorizedIds.containsAll(resourceIds)) {
                CommonCodes.PARAM_ERROR.newException();
            }
            Set<Long> validIds = safeSet(this.roleResourceMapper.selectValidResourceIds(resourceIds));

            // 所有选中资源还必须是实际存在的有效资源
            if (validIds.size() != resourceIds.size()) {
                CommonCodes.PARAM_ERROR.newException();
            }
            return null;
        });
    }

    /**
     * 统一空授权集合。
     * 无记录时返回空集合，供后续交集和差集判断。
     */
    private Set<Long> safeSet(Set<Long> ids) {
        return ids == null ? Set.of() : ids;
    }

    /**
     * 查询可见账号编号。
     * 在用户数据权限约束下过滤提交的用户标识。
     */
    private Set<Long> fetchVisibleUserIds(Set<Long> userIds) {
        // 没有候选用户时返回空的可见成员集合
        if (CollectionUtils.isEmpty(userIds)) {
            return new HashSet<>();
        }
        return this.userMapper.selectList(new LambdaQueryWrapper<UserEntity>()
                        .select(UserEntity::getId)
                        .in(UserEntity::getId, userIds))
                .stream()
                .map(UserEntity::getId)
                .collect(Collectors.toSet());
    }

    /**
     * 检查角色名称冲突。
     * 比对已有角色名称并排除当前记录。
     */
    private boolean isDuplicateName(RoleAoeBo bo) {
        return this.mapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getName, bo.getName().trim())
                .ne(bo.getId() != null && bo.getId() != 0L, RoleEntity::getId, bo.getId())) > 0;
    }

    /**
     * 判断资源是否已选。
     * 只接收明确勾选的有效资源对象。
     */
    private boolean isCheckedResource(ModuleResourcesVo resource) {
        return resource != null && resource.getChecked() != null && resource.getChecked() == 1;
    }

    /**
     * 整理授权目标集合。
     * 清除空编号和重复项，统一后续授权比较。
     */
    private Set<Long> sanitizeIds(Collection<Long> ids) {
        // 未提供编号时返回空的去重集合
        if (CollectionUtils.isEmpty(ids)) {
            return new HashSet<>();
        }
        return ids.stream()
                .filter(id -> id != null && id != 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 判断角色字段是否已填写。
     * 空值或全部为空白字符时视为未填写。
     */
    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /**
     * 查询角色变更影响范围。
     * 批量汇总关联用户，供权限失效处理。
     */
    private Set<Long> fetchUsersByRoleIds(Set<Long> roleIds) {
        // 没有角色发生变化时无需反查关联用户
        if (CollectionUtils.isEmpty(roleIds)) {
            return new HashSet<>();
        }
        LambdaQueryWrapper<RoleUserEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(RoleUserEntity::getRoleId, roleIds);
        wrapper.select(RoleUserEntity::getUserId);
        return this.roleUserMapper.selectObjs(wrapper)
                .stream()
                .map(o -> (Long) o)
                .collect(Collectors.toSet());
    }

    /**
     * 刷新账号授权版本。
     * 递增受影响用户的版本，使旧凭据无法沿用原权限。
     */
    private void incrementPermVer(Set<Long> userIds) {
        // 没有目标用户时跳过用户范围处理
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }

        // 逐个提升受影响用户的权限版本
        for (Long userId : userIds) {
            this.userMapper.incrementPermVer(userId);
        }
        this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
    }

    /**
     * 汇总平台核心库中可用于角色授权的模块、资源和已授权标识。
     */
    private static final class CoreGrantOptions {
        // 可供授权的菜单模块集合
        private final List<ModuleEntity> modules;

        // 可供授权的接口资源集合
        private final List<ModuleResources> resources;

        // 已授权的资源 ID 集合
        private final Set<Long> authorizedIds;

        /**
         * 封装平台授权选项。
         * 保存核心数据源提供的模块与资源范围。
         */
        private CoreGrantOptions(List<ModuleEntity> modules, List<ModuleResources> resources,
                                 Set<Long> authorizedIds) {
            this.modules = modules;
            this.resources = resources;
            this.authorizedIds = authorizedIds;
        }
    }
}

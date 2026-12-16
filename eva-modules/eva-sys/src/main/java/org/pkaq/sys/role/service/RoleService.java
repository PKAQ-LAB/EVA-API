package org.pkaq.sys.role.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.event.ModuleResourceChangedEvent;
import org.pkaq.core.event.ModuleResourceChangedEvent.ChangeReason;
import org.pkaq.core.mvc.bo.IdCodeBo;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.vo.PageVo;
import org.pkaq.core.mybatis.mvc.service.StdService;
import org.pkaq.sys.post.entity.PostEntity;
import org.pkaq.sys.post.mapper.PostMapper;
import org.pkaq.core.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.core.mybatis.tenant.TenantSchema;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.mybatis.util.PageResult;
import org.pkaq.core.mybatis.util.TreeHelper;
import org.pkaq.core.mybatis.enums.DataPermissionEnumm;
import org.pkaq.sys.organization.mapper.OrganizationMapper;
import org.pkaq.sys.organization.entity.OrganizationEntity;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.tenant.TenantContext;
import org.pkaq.core.util.CollUtils;
import org.pkaq.sys.SysCodes;
import org.pkaq.sys.module.mapper.ModuleMapper;
import org.pkaq.sys.module.convert.ModuleConvert;
import org.pkaq.sys.module.entity.ModuleEntity;
import org.pkaq.sys.module.entity.ModuleResources;
import org.pkaq.sys.module.vo.ModuleDetailVo;
import org.pkaq.sys.module.vo.ModuleResourcesVo;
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
import org.pkaq.sys.user.convert.UserConvert;
import org.pkaq.sys.user.entity.UserEntity;
import org.pkaq.sys.user.bo.UserQueryBo;
import org.pkaq.sys.user.mapper.UserMapper;
import org.pkaq.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
    private final OrganizationMapper organizationMapper;

    private final RoleResourceMapper roleResourceMapper;

    private final RoleUserMapper roleUserMapper;

    private final ModuleMapper moduleMapper;

    private final UserMapper userMapper;

    private final TenantResourceMapper tenantResourceMapper;

    private final UserConvert userConvert;

    private final RoleConvert roleConvert;

    private final ModuleConvert moduleConvert;

    private final ApplicationEventPublisher eventPublisher;

    private final CoreSchemaExecutor coreSchemaExecutor;

    private final EvaConfig evaConfig;
    private final PostMapper postMapper;

    private final JdbcTemplate jdbcTemplate;

    /**
     * 根据ID查询角色详情。
     *
     * @param id 角色ID
     * @return 角色详情
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleDetailVo getRole(Long id) {
        CommonCodes.NULL_ID.assertNotNull(id);
        RoleEntity entity = this.mapper.selectById(id);
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        return this.roleConvert.toVo(entity);
    }

    /**
     * 分页查询角色列表，角色名称和角色编码使用模糊查询。
     *
     * @param page 查询条件
     * @return 角色分页列表
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public PageVo listPage(RoleQueryBo page) {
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
     *
     * @param ids 角色ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void delete(Set<Long> ids) {
        if (CollUtils.isEmpty(ids)) {
            return;
        }
        Set<Long> roleIds = sanitizeIds(ids);
        if (CollUtils.isEmpty(roleIds)) {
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
     *
     * @param bo 角色保存参数
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void editUniqueCode(RoleAoeBo bo) {
        if (bo == null || !hasText(bo.getCode()) || !hasText(bo.getName())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        RoleEntity origin = bo.getId() != null && bo.getId() != 0L ? ensureRoleEditable(bo.getId()) : null;
        boolean scopeOmitted = bo.getDataScope() == null;
        boolean dataPermissionEnabled = evaConfig.getDataPermission().isEnable();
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
        if (this.isUnique(codeCheck) || isDuplicateName(bo)) {
            CommonCodes.DUPLICATE_CODE_ERROR.newException();
            return;
        }
        RoleEntity entity = this.roleConvert.fromBo(bo);
        if (!dataPermissionEnabled) {
            entity.setDataScope(origin == null ? "0000" : origin.getDataScope());
            entity.setDataOrgIds(origin == null ? "" : origin.getDataOrgIds());
            entity.setDataPostIds(origin == null ? "" : origin.getDataPostIds());
        }
        if (origin != null) {
            // 普通编辑保留可信原状态，冻结切换仍由专用操作处理。
            entity.setFrozen(origin.getFrozen());
            if (scopeOmitted) {
                entity.setDataPostIds(origin.getDataPostIds());
            }
        }
        this.mapper.insertOrUpdate(entity);
        if (bo.getId() != null && bo.getId() != 0L) {
            incrementPermVer(fetchUsersByRoleIds(Set.of(bo.getId())));
        }
    }

    /**
     * 切换角色冻结状态，并刷新受影响用户权限版本号。
     *
     * @param ids 角色ID集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void switchFrozen(SingleArray<Long> ids) {
        if (ids == null || CollUtils.isEmpty(ids.getParam())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        Set<Long> roleIds = sanitizeIds(ids.getParam());
        Set<Long> affectedUsers = fetchUsersByRoleIds(roleIds);

        for (Long roleId : roleIds) {
            RoleEntity role = this.mapper.selectById(roleId);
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
     *
     * @param idCodeBo 编码校验参数
     * @return true 表示已存在
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public boolean isUnique(IdCodeBo idCodeBo) {
        if (idCodeBo == null || idCodeBo.getCode() == null) {
            return false;
        }
        String code = idCodeBo.getCode().trim();
        if (!code.toUpperCase().startsWith(CommonConstant.AUTH_PREFIX)) {
            code = CommonConstant.AUTH_PREFIX + code;
        }
        code = code.toUpperCase();

        var wrapper = Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getCode, code)
                .ne(idCodeBo.getId() != null && idCodeBo.getId() != 0L, RoleEntity::getId, idCodeBo.getId());

        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 获取角色可授权的模块资源树，并标记当前角色已授权资源。
     *
     * @param roleModule 角色授权查询参数
     * @return 角色授权模块资源
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleGrantedModuleVo fetchResource(RoleResourceRefBo roleModule) {
        if (roleModule == null || roleModule.getRoleId() == null) {
            CommonCodes.PARAM_ERROR.newException();
            return null;
        }
        Long roleId = roleModule.getRoleId();
        ensureRoleExists(roleId);

        if (this.evaConfig.getTenant().isSchemaMode()) {
            return fetchSchemaModeResources(roleId);
        }

        Long curUid = ThreadUserHelper.getUserId();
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
            if (module != null) {
                module.setResources(moduleResources);
                if (moduleResources.stream().anyMatch(this::isCheckedResource)) {
                    moduleChecked.add(moduleId);
                }
            }
        });

        return this.roleConvert.toGrantedModuleVo(TreeHelper.buildTree(grantedModuleMap.values()), moduleChecked);
    }

    /**
     * 保存角色-资源关系，采用 diff 模式避免无意义删除插入。
     *
     * @param role 角色资源授权参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void grantResource(RoleResourceRefBo role) {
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

        if (!toDelete.isEmpty()) {
            this.roleResourceMapper.delete(new LambdaQueryWrapper<RoleResourceEntity>()
                    .eq(RoleResourceEntity::getRoleId, roleId)
                    .in(RoleResourceEntity::getResourceId, toDelete));
        }
        if (!toInsert.isEmpty()) {
            for (Long resourceId : toInsert) {
                RoleResourceEntity ref = new RoleResourceEntity();
                ref.setRoleId(roleId);
                ref.setResourceId(resourceId);
                this.roleResourceMapper.insert(ref);
            }
        }

        if (!toDelete.isEmpty() || !toInsert.isEmpty()) {
            this.eventPublisher.publishEvent(new ModuleResourceChangedEvent(this, roleId, ChangeReason.ROLE_RESOURCE_CHANGED));
            incrementPermVer(fetchUsersByRoleIds(Set.of(roleId)));
        }
    }

    /**
     * 获取角色绑定用户列表。
     *
     * @param roleId 角色ID
     * @param deptId 部门ID
     * @return 角色授权用户
     */
    @Override
    @Transactional(readOnly = true)
    @TenantSchema
    public RoleGrantedUserVo listUser(Long roleId, Long deptId) {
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
     *
     * @param role 角色用户授权参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    @TenantSchema
    public void grantUser(RoleUserRefBo role) {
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

        if (!toDelete.isEmpty()) {
            this.roleUserMapper.delete(new LambdaQueryWrapper<RoleUserEntity>()
                    .eq(RoleUserEntity::getRoleId, roleId)
                    .in(RoleUserEntity::getUserId, toDelete));
        }
        if (!toInsert.isEmpty()) {
            for (Long userId : toInsert) {
                RoleUserEntity ref = new RoleUserEntity();
                ref.setRoleId(roleId);
                ref.setUserId(userId);
                this.roleUserMapper.insert(ref);
            }
        }

        if (!toDelete.isEmpty() || !toInsert.isEmpty()) {
            incrementPermVer(affectedUsers);
        }
    }

    private void ensureRoleExists(Long roleId) {
        if (roleId == null || this.mapper.selectById(roleId) == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(roleId);
        }
    }

    private RoleEntity ensureRoleEditable(Long roleId) {
        RoleEntity role = this.mapper.selectById(roleId);
        if (role == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(roleId);
            return null;
        }
        if (role.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
        return role;
    }

    private void validateDataScope(RoleAoeBo bo, RoleEntity origin) {
        if (origin != null && bo.getDataScope() == null) {
            // 未提交范围表示未修改，连同原组织关联保留，不能通过默认值扩大权限。
            bo.setDataScope(origin.getDataScope());
            bo.setDataOrgIds(origin.getDataOrgIds());
            bo.setDataPostIds(storedPostIds(origin.getDataPostIds()));
            if (!"0006".equals(origin.getDataScope())) {
                return;
            }
        }
        DataPermissionEnumm scope = DataPermissionEnumm.getByCode(bo.getDataScope());
        if (scope == null || Set.of("0004", "0005").contains(bo.getDataScope())) {
            CommonCodes.PARAM_ERROR.newException();
        }
        validatePostScope(bo, origin);
        if (origin != null && "0003".equals(bo.getDataScope())
                && bo.getDataScope().equals(origin.getDataScope()) && bo.getDataOrgIds() == null) {
            bo.setDataOrgIds(origin.getDataOrgIds());
        }
        Set<Long> orgIds = new HashSet<>();
        if (hasText(bo.getDataOrgIds())) {
            try {
                for (String value : bo.getDataOrgIds().split(",", -1)) {
                    if (!value.trim().matches("[0-9]+")) {
                        throw new IllegalArgumentException();
                    }
                    long orgId = Long.parseLong(value.trim());
                    if (orgId <= 0L) {
                        throw new IllegalArgumentException();
                    }
                    if (!orgIds.add(orgId) && this.evaConfig.isStandaloneMode()) {
                        CommonCodes.PARAM_ERROR.newException();
                    }
                }
            } catch (IllegalArgumentException exception) {
                CommonCodes.PARAM_ERROR.newException();
            }
        }
        if ("0003".equals(bo.getDataScope()) && orgIds.isEmpty()) {
            CommonCodes.PARAM_ERROR.newException();
        }
        if (!orgIds.isEmpty()) {
            if (!this.evaConfig.isStandaloneMode() && !this.evaConfig.isPlatformMode()
                    && !this.evaConfig.isSaasMode()) {
                CommonCodes.PERMISSION_DENY.newException();
            }
            LambdaQueryWrapper<OrganizationEntity> query = new LambdaQueryWrapper<OrganizationEntity>()
                    .select(OrganizationEntity::getId).in(OrganizationEntity::getId, orgIds);
            if (this.evaConfig.isStandaloneMode()) {
                requireStandaloneOrgSource();
                query.and(ownership -> ownership.isNull(OrganizationEntity::getTenantId)
                        .or().eq(OrganizationEntity::getTenantId, 0L));
            } else {
                query.eq(OrganizationEntity::getTenantId, ThreadUserHelper.getTenantId());
            }
            Set<Long> visibleIds = this.organizationMapper.selectList(query)
                    .stream().map(OrganizationEntity::getId).collect(Collectors.toSet());
            if (!visibleIds.equals(orgIds)) {
                CommonCodes.PARAM_ERROR.newException();
            }
        }
    }

    /** 历史岗位配置整体解析，不过滤非法片段后继续授权。 */
    private List<Long> storedPostIds(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        try {
            if (!csv.matches("[1-9][0-9]*(,[1-9][0-9]*)*")) {
                CommonCodes.PARAM_ERROR.newException();
            }
            return java.util.Arrays.stream(csv.split(",")).map(Long::valueOf).toList();
        } catch (NumberFormatException exception) {
            CommonCodes.PARAM_ERROR.newException();
            return List.of();
        }
    }

    /** 所选岗位全量验证通过后才允许角色写入，不把坏ID静默过滤。 */
    private void validatePostScope(RoleAoeBo bo, RoleEntity origin) {
        if (!"0006".equals(bo.getDataScope())) {
            if (bo.getDataPostIds() != null && !bo.getDataPostIds().isEmpty()) {
                CommonCodes.PARAM_ERROR.newException();
            }
            bo.setDataPostIds(List.of());
            return;
        }
        if (hasText(bo.getDataOrgIds())) {
            CommonCodes.PARAM_ERROR.newException();
        }
        bo.setDataOrgIds("");
        if (bo.getDataPostIds() == null && origin != null && "0006".equals(origin.getDataScope())) {
            bo.setDataPostIds(storedPostIds(origin.getDataPostIds()));
        }
        List<Long> ids = bo.getDataPostIds();
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id <= 0L)
                || new HashSet<>(ids).size() != ids.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
        String schema = this.evaConfig.getTenant().isSchemaMode()
                ? TenantContext.schemaName() : this.evaConfig.getTenant().getStandaloneSchema();
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        if (user == null || user.getUserId() <= 0L || schema == null
                || !schema.matches("[a-z_][a-z0-9_]{0,62}")
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || this.jdbcTemplate.getDataSource() == null
                || !TransactionSynchronizationManager.hasResource(this.jdbcTemplate.getDataSource())) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        if (this.evaConfig.getTenant().isSchemaMode()) {
            if (user.getTenantId() <= 0L || !Long.valueOf(user.getTenantId()).equals(TenantContext.tenantId())) {
                CommonCodes.PERMISSION_DENY.newException();
            }
        } else if (!this.evaConfig.isStandaloneMode() || this.evaConfig.getTenant().isEnable()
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
        if (!schema.equals(source.get("source")) || !schema.equals(source.get("post_source"))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        LambdaQueryWrapper<PostEntity> query = new LambdaQueryWrapper<PostEntity>()
                .select(PostEntity::getId).in(PostEntity::getId, ids)
                .in(PostEntity::getFrozen, FrozenEnumm.UN_FROZEN, FrozenEnumm.READ_ONLY);
        if (!this.evaConfig.getTenant().isSchemaMode()) {
            query.and(owner -> owner.isNull(PostEntity::getTenantId).or().eq(PostEntity::getTenantId, 0L));
        }
        Set<Long> actual = this.postMapper.selectList(query).stream().map(PostEntity::getId)
                .collect(Collectors.toSet());
        if (!actual.equals(new HashSet<>(ids))) {
            CommonCodes.PARAM_ERROR.newException();
        }
        bo.setDataPostIds(ids.stream().sorted().toList());
    }

    /** 仅在同一可信事务和唯一组织表来源已核实后兼容单体历史NULL归属。 */
    private void requireStandaloneOrgSource() {
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        String schema = this.evaConfig.getTenant().getStandaloneSchema();
        if (this.evaConfig.getTenant().isEnable() || this.evaConfig.getTenant().isSchemaMode()
                || user == null || user.getUserId() <= 0L || user.getTenantId() != 0L
                || schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        Long tenant = TenantContext.tenantId();
        String boundSchema = TenantContext.schemaName();
        if ((tenant != null || boundSchema != null)
                && (!Long.valueOf(0L).equals(tenant) || !schema.equals(boundSchema))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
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
        if (!schema.equals(source.get("current_schema_name"))
                || !schema.equals(source.get("organization_schema_name"))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    private void ensureRolesEditable(Set<Long> roleIds) {
        if (CollUtils.isEmpty(roleIds)) {
            return;
        }
        Long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                .in(RoleEntity::getId, roleIds)
                .eq(RoleEntity::getFrozen, FrozenEnumm.READ_ONLY));
        if (readOnlyCount != null && readOnlyCount > 0L) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    private void ensureResourcesValid(Set<Long> resourceIds) {
        if (CollUtils.isEmpty(resourceIds)) {
            return;
        }
        Set<Long> validIds = this.roleResourceMapper.selectValidResourceIds(resourceIds);
        if (validIds == null || validIds.size() != resourceIds.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    private void ensureTenantResourcesAuthorized(Set<Long> resourceIds) {
        if (CollUtils.isEmpty(resourceIds)) {
            return;
        }
        long tenantId = ThreadUserHelper.getTenantId();
        if (tenantId <= 0L) {
            return;
        }
        Set<Long> authorizedIds = this.tenantResourceMapper.selectAuthorizedResourceIds(tenantId);
        if (authorizedIds == null || !authorizedIds.containsAll(resourceIds)) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    private void ensureUsersValid(Set<Long> userIds) {
        if (CollUtils.isEmpty(userIds)) {
            return;
        }
        Set<Long> validIds = this.userMapper.selectList(new LambdaQueryWrapper<UserEntity>()
                        .select(UserEntity::getId)
                        .in(UserEntity::getId, userIds)
                        .eq(UserEntity::getFrozen, FrozenEnumm.UN_FROZEN))
                .stream()
                .map(UserEntity::getId)
                .collect(Collectors.toSet());
        if (validIds.size() != userIds.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    private RoleGrantedModuleVo fetchSchemaModeResources(Long roleId) {
        Set<Long> selectedIds = this.roleResourceMapper.selectList(
                        new LambdaQueryWrapper<RoleResourceEntity>()
                                .select(RoleResourceEntity::getResourceId)
                                .eq(RoleResourceEntity::getRoleId, roleId))
                .stream()
                .map(RoleResourceEntity::getResourceId)
                .collect(Collectors.toSet());
        long tenantId = ThreadUserHelper.getTenantId();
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

    private RoleGrantedModuleVo buildGrantedModuleVo(List<ModuleEntity> modules, List<ModuleResources> resources) {
        Set<Long> visibleModuleIds = resources.stream()
                .map(ModuleResources::getMainId)
                .collect(Collectors.toSet());
        Map<Long, ModuleEntity> allModules = modules.stream()
                .collect(Collectors.toMap(ModuleEntity::getId, item -> item, (left, right) -> left));
        Set<Long> pending = new HashSet<>(visibleModuleIds);
        while (!pending.isEmpty()) {
            Long moduleId = pending.iterator().next();
            pending.remove(moduleId);
            ModuleEntity module = allModules.get(moduleId);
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
            if (module != null) {
                module.setResources(moduleResources);
                if (moduleResources.stream().anyMatch(this::isCheckedResource)) {
                    moduleChecked.add(moduleId);
                }
            }
        });
        return this.roleConvert.toGrantedModuleVo(TreeHelper.buildTree(moduleMap.values()), moduleChecked);
    }

    private void ensureSchemaResourcesAuthorized(Set<Long> resourceIds) {
        if (CollUtils.isEmpty(resourceIds)) {
            return;
        }
        long tenantId = ThreadUserHelper.getTenantId();
        this.coreSchemaExecutor.execute(jdbcTemplate -> {
            Set<Long> authorizedIds = safeSet(this.tenantResourceMapper.selectAuthorizedResourceIds(tenantId));
            if (!authorizedIds.containsAll(resourceIds)) {
                CommonCodes.PARAM_ERROR.newException();
            }
            Set<Long> validIds = safeSet(this.roleResourceMapper.selectValidResourceIds(resourceIds));
            if (validIds.size() != resourceIds.size()) {
                CommonCodes.PARAM_ERROR.newException();
            }
            return null;
        });
    }

    private Set<Long> safeSet(Set<Long> ids) {
        return ids == null ? Set.of() : ids;
    }

    private Set<Long> fetchVisibleUserIds(Set<Long> userIds) {
        if (CollUtils.isEmpty(userIds)) {
            return new HashSet<>();
        }
        return this.userMapper.selectList(new LambdaQueryWrapper<UserEntity>()
                        .select(UserEntity::getId)
                        .in(UserEntity::getId, userIds))
                .stream()
                .map(UserEntity::getId)
                .collect(Collectors.toSet());
    }

    private boolean isDuplicateName(RoleAoeBo bo) {
        return this.mapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getName, bo.getName().trim())
                .ne(bo.getId() != null && bo.getId() != 0L, RoleEntity::getId, bo.getId())) > 0;
    }

    private boolean isCheckedResource(ModuleResourcesVo resource) {
        return resource != null && resource.getChecked() != null && resource.getChecked() == 1;
    }

    private Set<Long> sanitizeIds(Collection<Long> ids) {
        if (CollUtils.isEmpty(ids)) {
            return new HashSet<>();
        }
        return ids.stream()
                .filter(id -> id != null && id != 0L)
                .collect(Collectors.toSet());
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private Set<Long> fetchUsersByRoleIds(Set<Long> roleIds) {
        if (CollUtils.isEmpty(roleIds)) {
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

    private void incrementPermVer(Set<Long> userIds) {
        if (CollUtils.isEmpty(userIds)) {
            return;
        }
        for (Long userId : userIds) {
            this.userMapper.incrementPermVer(userId);
        }
        this.eventPublisher.publishEvent(ClientVersionChanges.permissions());
    }

    private static final class CoreGrantOptions {
        private final List<ModuleEntity> modules;
        private final List<ModuleResources> resources;
        private final Set<Long> authorizedIds;

        private CoreGrantOptions(List<ModuleEntity> modules, List<ModuleResources> resources,
                                 Set<Long> authorizedIds) {
            this.modules = modules;
            this.resources = resources;
            this.authorizedIds = authorizedIds;
        }
    }
}

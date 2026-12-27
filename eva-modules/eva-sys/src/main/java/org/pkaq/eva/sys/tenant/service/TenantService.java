package org.pkaq.eva.sys.tenant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.event.ModuleResourceChangedEvent.ChangeReason;
import org.pkaq.eva.access.event.ModuleResourceChangedEvent;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.account.IAccountCreation;
import org.pkaq.eva.account.event.UserOfflineEvent.OfflineReason;
import org.pkaq.eva.account.event.UserOfflineEvent;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.util.PageResult;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.role.mapper.RoleResourceMapper;
import org.pkaq.eva.sys.tenant.bo.TenantAoeBo;
import org.pkaq.eva.sys.tenant.bo.TenantCheckBo;
import org.pkaq.eva.sys.tenant.bo.TenantQueryBo;
import org.pkaq.eva.sys.tenant.convert.TenantConvert;
import org.pkaq.eva.sys.tenant.entity.TenantEntity;
import org.pkaq.eva.sys.tenant.entity.TenantResourceEntity;
import org.pkaq.eva.sys.tenant.mapper.TenantAuthorizationMapper;
import org.pkaq.eva.sys.tenant.mapper.TenantMapper;
import org.pkaq.eva.sys.tenant.mapper.TenantResourceMapper;
import org.pkaq.eva.sys.tenant.util.TenantCodeRules;
import org.pkaq.eva.sys.tenant.vo.TenantDetailVo;
import org.pkaq.eva.sys.tenant.vo.TenantListVo;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 租户管理服务。
 * <p>
 * 维护租户基础信息、租户管理员、授权用户数、授权时间、授权资源和用户下线事件。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class TenantService extends StdService<TenantMapper, TenantEntity> implements ITenantService {

    // 租户授权资源数据访问接口
    private final TenantResourceMapper tenantResourceMapper;

    // 租户角色和套餐授权数据访问接口
    private final TenantAuthorizationMapper tenantAuthorizationMapper;

    // 角色与资源授权关系数据访问接口
    private final RoleResourceMapper roleResourceMapper;

    // 业务数据与持久化模型转换器
    private final TenantConvert convert;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    // 租户数据库模式初始化服务
    private final TenantSchemaProvisioner tenantSchemaProvisioner;

    // 租户本地管理员授权同步服务
    private final TenantLocalAdminService tenantLocalAdminService;

    // 租户私有账号维护服务
    private final TenantPrivateAccountService tenantPrivateAccountService;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 切换租户冻结状态，并级联冻结或解冻租户下普通用户。
     * 校验维护范围，冻结时处理受影响的在线用户。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void switchFrozen(SingleArray<Long> ids) {
        requireSchemaTenantMode();

        // 未选择租户时跳过状态切换
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            return;
        }

        // 逐条检查所选租户是否允许切换状态
        for (Long id : ids.getParam()) {
            TenantEntity self = this.mapper.selectById(id);

            // 跳过不存在和受只读保护的租户
            if (self == null || self.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }
            FrozenEnumm target = self.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN
                    : FrozenEnumm.FROZEN;

            // 业务处理
            this.mapper.update(null, new LambdaUpdateWrapper<TenantEntity>()
                    .eq(TenantEntity::getId, id)
                    .set(TenantEntity::getFrozen, target));

            // schema 模式仅使旧令牌失效，避免解冻租户时误解冻人工冻结的用户。
            Set<Long> affectedUsers = tenantPrivateAccountService.incrementAllPermVersions(id);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions(id));

            // 租户冻结后通知该租户的会话下线
            if (target == FrozenEnumm.FROZEN) {
                eventPublisher.publishEvent(new UserOfflineEvent(
                        this, id, affectedUsers, OfflineReason.TENANT_FROZEN));
            }
        }
    }

    /**
     * 删除租户，并清理租户下用户后发布用户下线事件。
     * 核实只读限制并同步处理私有账号和已有登录。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void delete(Set<Long> ids) {
        requireSchemaTenantMode();

        // 没有选中租户时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }

        ensureTenantsEditable(ids);

        // 按租户逐一处理删除相关的授权和会话
        for (Long tenantId : ids) {
            // 必须在 core 租户记录删除前解析并进入目标 schema。
            Set<Long> affectedUsers = tenantPrivateAccountService.softDeleteTenantAccounts(tenantId);
            this.mapper.deleteById(tenantId);
            this.eventPublisher.publishEvent(ClientVersionChanges.permissions(tenantId));
            eventPublisher.publishEvent(new UserOfflineEvent(
                    this, tenantId, affectedUsers, OfflineReason.TENANT_DELETED));
        }
    }

    /**
     * 新增或编辑租户，并同步租户授权资源。
     * 校验授权期限和账号限额，维护租户资料及资源授权。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void edit(TenantAoeBo editBo) {
        requireSchemaTenantMode();

        // 租户维护请求不能为空
        if (editBo == null) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        boolean isNew = editBo.getId() == null || editBo.getId() == 0L;

        // 租户编码必须满足专属命名空间的命名规则
        if (!TenantCodeRules.isValid(editBo.getCode())) {
            SysCodes.TENANT_CODE_INVALID.newException();
        }

        // 在创建租户和私库前校验初始凭据。
        if (isNew) {
            // 管理员初始密码缺失时不能初始化租户。
            if (!StringUtils.hasText(editBo.getAdminPass())) {
                CommonCodes.PARAM_ERROR.newException();
            }
            IAccountCreation.validatePasswordLength(editBo.getAdminPass());
        }
        long tenantId = isNew ? IdWorker.getId() : editBo.getId();
        editBo.setId(tenantId);

        // 编辑租户前先读取原始配置
        if (!isNew) {
            TenantEntity existing = this.mapper.selectById(tenantId);
            ensureTenantEditable(existing);

            // 租户创建后禁止修改与库名绑定的编码
            if (!editBo.getCode().equals(existing.getCode())) {
                SysCodes.TENANT_CODE_IMMUTABLE.newException();
            }
        }

        // 编码不得与其他租户的保留记录冲突
        if (this.mapper.countCodeAll(editBo.getCode(), isNew ? null : tenantId) > 0L) {
            SysCodes.TENANT_CODE_ALREADY_EXIST.newException();
        }
        validateTenantAuth(editBo);

        TenantEntity entity = this.convert.boToEntity(editBo);

        // 新建租户时分配管理员身份并初始化租户
        if (isNew) {
            long adminId = IdWorker.getId();
            entity.setAdminId(adminId);
            this.mapper.insert(entity);
            this.tenantSchemaProvisioner.provision(tenantId);

            tenantPrivateAccountService.createRootOrganizationAndAdministrator(
                    tenantId, adminId, editBo.getCode(), editBo.getName(),
                    editBo.getAdminAccount(), editBo.getAdminPass());
            syncTenantAuthorization(tenantId, editBo);
            return;
        }

        entity.setCode(null);
        entity.setAdminId(null);

        TenantEntity origin = this.mapper.selectOne(new LambdaQueryWrapper<TenantEntity>()
                .select(TenantEntity::getAuthUserCount)
                .eq(TenantEntity::getId, tenantId));
        int originAuthUserCount = origin == null ? 0 : origin.getAuthUserCount();

        this.mapper.updateById(entity);

        // 授权人数发生变化时重新核算可用账号
        if (editBo.getAuthUserCount() != originAuthUserCount) {
            handleAuthUserCountChanged(tenantId, editBo.getAuthUserCount());
        }

        // 仅在提交授权字段时同步租户的资源范围
        if (editBo.getResourceIds() != null || editBo.getRoleIds() != null || editBo.getPackageIds() != null) {
            syncTenantAuthorization(tenantId, editBo);
        }

        // 租户到期后立即撤销其用户的在线会话
        if (isExpired(editBo.getExpirationDate())) {
            offlineTenantUsers(tenantId, OfflineReason.TENANT_FROZEN);
        }
    }

    /**
     * 查询租户详情。
     * 按编号返回租户配置及已分配的授权来源。
     */
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public TenantDetailVo get(Long id) {
        requireSchemaTenantMode();
        TenantEntity entity = this.mapper.selectById(id);

        // 租户不存在时终止详情查询
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        TenantDetailVo vo = this.convert.entityToVo(entity);
        vo.setAdminAccount(tenantPrivateAccountService.findAdministratorAccount(id, entity.getAdminId()));
        vo.setResourceIds(this.tenantResourceMapper.selectAuthorizedResourceIds(id));
        vo.setRoleIds(this.tenantAuthorizationMapper.selectGrantedRoleIds(id));
        vo.setPackageIds(this.tenantAuthorizationMapper.selectGrantedPackageIds(id));
        return vo;
    }

    /**
     * 分页查询租户列表。
     * 应用平台筛选条件并转换为管理列表。
     */
    public PageVo<TenantListVo> listPage(TenantQueryBo queryBo) {
        requireSchemaTenantMode();
        LambdaQueryWrapper<TenantEntity> wrapper = new LambdaQueryWrapper<>();

        // 有筛选参数时才追加租户查询条件
        if (queryBo != null) {
            wrapper.like(queryBo.getName() != null && !queryBo.getName().isEmpty(),
                    TenantEntity::getName, queryBo.getName());
            wrapper.like(queryBo.getCode() != null && !queryBo.getCode().isEmpty(),
                    TenantEntity::getCode, queryBo.getCode());
            wrapper.like(queryBo.getCardNo() != null && !queryBo.getCardNo().isEmpty(),
                    TenantEntity::getCardNo, queryBo.getCardNo());
            wrapper.like(queryBo.getContactName() != null && !queryBo.getContactName().isEmpty(),
                    TenantEntity::getContactName, queryBo.getContactName());
        }
        wrapper.orderByDesc(TenantEntity::getUtcModify);

        int pageNo = queryBo == null ? 1 : queryBo.getPageNo();
        int pageSize = queryBo == null ? 10 : queryBo.getPageSize();

        PageResult<TenantEntity> pagination = new PageResult<>(pageNo, pageSize);
        return this.mapper.selectPage(pagination, wrapper).map(this.convert::entityToListVo);
    }

    /**
     * 校验租户 code 或 name 是否重复。
     * 排除当前记录后检查编码等租户标识是否已被占用。
     */
    public boolean checkUnique(TenantCheckBo checkBo) {
        requireSchemaTenantMode();

        // 缺少查询条件时不执行租户查重
        if (checkBo == null) {
            return false;
        }
        Long excludedId = null != checkBo.getId() && 0L != checkBo.getId() ? checkBo.getId() : null;

        // 核查租户编码时同时考虑保留的历史记录
        if (StringUtils.hasText(checkBo.getCode()) && this.mapper.countCodeAll(checkBo.getCode(), excludedId) > 0L) {
            return true;
        }

        // 未提供租户名称时无需继续检查重名
        if (!StringUtils.hasText(checkBo.getName())) {
            return false;
        }
        LambdaQueryWrapper<TenantEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantEntity::getName, checkBo.getName());

        // 编辑租户查重时排除当前租户
        if (checkBo.getId() != null && checkBo.getId() != 0L) {
            wrapper.ne(TenantEntity::getId, checkBo.getId());
        }
        return this.mapper.selectCount(wrapper) > 0;
    }

    // ------------------------------------------------------------------
    // 私有辅助方法
    // ------------------------------------------------------------------

    /**
     * 租户授权用户数下调时，仅冻结目标 schema 中的超额普通账号。
     * 将新限额与现有账号使用量比较，处理超额用户。
     */
    private void handleAuthUserCountChanged(Long tenantId, int authUserCount) {
        TenantEntity tenant = this.mapper.selectById(tenantId);

        // 缺少租户管理员信息时禁止调整账号配额
        if (null == tenant || null == tenant.getAdminId()) {
            throw new IllegalStateException("租户管理员不存在");
        }
        Set<Long> frozenUserIds = tenantPrivateAccountService.enforceUserLimit(
                tenantId, tenant.getAdminId(), authUserCount);

        // 通知因配额缩减而被冻结的账号下线
        if (!frozenUserIds.isEmpty()) {
            eventPublisher.publishEvent(new UserOfflineEvent(
                    this, tenantId, frozenUserIds, OfflineReason.TENANT_FROZEN));
        }
    }

    /**
     * 校验租户授权参数。
     * 核实人数下限、有效期限及资源或授权来源参数。
     */
    private void validateTenantAuth(TenantAoeBo bo) {
        // 授权至少保留一个账号名额并明确到期日
        if (bo.getAuthUserCount() < 1 || bo.getExpirationDate() == null) {
            CommonCodes.PARAM_ERROR.newException();
        }
        Set<Long> resourceIds = sanitizeIds(bo.getResourceIds());

        // 提交资源授权时核实资源是否有效
        if (!resourceIds.isEmpty()) {
            Set<Long> validIds = this.roleResourceMapper.selectValidResourceIds(resourceIds);

            // 存在无效资源时拒绝本次租户授权
            if (validIds == null || validIds.size() != resourceIds.size()) {
                CommonCodes.PARAM_ERROR.newException();
            }
        }
    }

    /**
     * 同步租户授权资源，并清理租户角色中越界的资源授权。
     * 按本次选择替换对应租户的资源关系。
     */
    private void syncTenantResources(Long tenantId, Set<Long> resourceIds) {
        this.tenantResourceMapper.delete(new LambdaQueryWrapper<TenantResourceEntity>()
                .eq(TenantResourceEntity::getTenantId, tenantId));

        // 逐项建立租户与授权资源的关联
        for (Long resourceId : resourceIds) {
            TenantResourceEntity entity = new TenantResourceEntity();
            entity.setTenantId(tenantId);
            entity.setResourceId(resourceId);
            this.tenantResourceMapper.insert(entity);
        }

        tenantPrivateAccountService.pruneRoleResources(tenantId, resourceIds);
        notifyTenantPermissionChanged(tenantId);
    }

    /**
     * 同步角色模板与套餐授权，并重新物化租户能力。
     * 区分直接授权与角色套餐授权，并据此整理有效资源。
     */
    private void syncTenantAuthorization(Long tenantId, TenantAoeBo bo) {
        // 直接授权模式按明确提交的资源同步
        if (usesLegacyResourceMode(bo)) {
            syncTenantResources(tenantId, sanitizeIds(bo.getResourceIds()));
            synchronizeTenantAdministrator(tenantId);
            return;
        }
        Set<Long> roleIds = bo.getRoleIds() == null
                ? tenantAuthorizationMapper.selectGrantedRoleIds(tenantId)
                : sanitizeIds(bo.getRoleIds());
        Set<Long> packageIds = bo.getPackageIds() == null
                ? tenantAuthorizationMapper.selectGrantedPackageIds(tenantId)
                : sanitizeIds(bo.getPackageIds());
        validateAuthorizationSources(roleIds, packageIds);

        tenantAuthorizationMapper.revokeRoleGrants(tenantId, roleIds);

        // 存在模板角色时写入租户与模板角色的关联
        if (!roleIds.isEmpty()) {
            tenantAuthorizationMapper.grantRoles(tenantId, roleIds);
        }
        tenantAuthorizationMapper.revokePackageGrants(tenantId, packageIds);

        // 存在授权套餐时建立租户与套餐的关联
        if (!packageIds.isEmpty()) {
            tenantAuthorizationMapper.grantPackages(tenantId, packageIds);
        }
        tenantAuthorizationMapper.clearTenantResources(tenantId);
        tenantAuthorizationMapper.insertDerivedTenantResources(tenantId);

        // resourceIds 是管理员对角色与套餐能力并集的裁剪，不能用于扩权。
        if (bo.getResourceIds() != null) {
            Set<Long> requested = sanitizeIds(bo.getResourceIds());
            Set<Long> derived = tenantResourceMapper.selectAuthorizedResourceIds(tenantId);

            // 禁止额外勾选角色和套餐未覆盖的资源
            if (!derived.containsAll(requested)) {
                CommonCodes.PARAM_ERROR.newException();
            }
            syncTenantResources(tenantId, requested);
            synchronizeTenantAdministrator(tenantId);
            return;
        }
        synchronizeTenantAdministrator(tenantId);
        notifyTenantPermissionChanged(tenantId);
    }

    /**
     * 同步租户管理员权限。
     * 依据租户当前授权更新管理员关联和可分配资源。
     */
    private void synchronizeTenantAdministrator(Long tenantId) {
        TenantEntity tenant = this.mapper.selectById(tenantId);

        // 租户或管理员身份缺失时不能同步管理员权限
        if (null == tenant || null == tenant.getAdminId()) {
            throw new IllegalStateException("租户管理员不存在");
        }
        tenantLocalAdminService.synchronize(tenantId, tenant.getAdminId());
    }

    /**
     * 确认租户管理能力已启用。
     * 拒绝在不支持租户隔离的环境内执行平台维护。
     */
    private void requireSchemaTenantMode() {
        // 租户集中维护只允许平台分库模式执行
        if (!evaConfig.isPlatformMode() || !evaConfig.getTenant().isSchemaMode()) {
            // standalone 和租户业务端均不得进入平台租户控制面。
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 批量核实租户可编辑性。
     * 对所有目标租户检查只读限制后再变更。
     */
    private void ensureTenantsEditable(Set<Long> ids) {
        long readOnlyCount = this.mapper.selectCount(new LambdaQueryWrapper<TenantEntity>()
                .in(TenantEntity::getId, ids)
                .eq(TenantEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 本批包含只读租户时禁止修改
        if (readOnlyCount > 0) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 保护只读租户。
     * 对禁止维护的租户拒绝更新或删除。
     */
    private void ensureTenantEditable(TenantEntity entity) {
        // 租户不存在时拒绝维护
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException();
            return;
        }

        // 禁止修改只读租户
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 旧客户端只提交 resourceIds 时继续使用直接授权真源。
     * 角色与套餐参数都未提交时按原资源集合处理。
     */
    static boolean usesLegacyResourceMode(TenantAoeBo bo) {
        return bo != null && bo.getRoleIds() == null && bo.getPackageIds() == null;
    }

    /**
     * 核实授权来源有效性。
     * 检查所选模板角色和套餐是否存在且可用。
     */
    private void validateAuthorizationSources(Set<Long> roleIds, Set<Long> packageIds) {
        // 拒绝使用不可用的模板角色向租户授权
        if (!roleIds.isEmpty() && !tenantAuthorizationMapper.selectInvalidTemplateRoleIds(roleIds).isEmpty()) {
            CommonCodes.PARAM_ERROR.newException();
        }

        // 拒绝向租户分配无效套餐
        if (!packageIds.isEmpty() && !tenantAuthorizationMapper.selectInvalidPackageIds(packageIds).isEmpty()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 处理租户授权变化。
     * 收回越界角色资源并通知相关权限缓存和用户状态更新。
     */
    private void notifyTenantPermissionChanged(Long tenantId) {
        Set<Long> roleIds = tenantPrivateAccountService.pruneRoleResources(
                tenantId, tenantResourceMapper.selectAuthorizedResourceIds(tenantId));

        // 存在受影响的角色时通知角色授权刷新
        if (!roleIds.isEmpty()) {
            eventPublisher.publishEvent(new ModuleResourceChangedEvent(
                    this, tenantId, roleIds, ChangeReason.ROLE_RESOURCE_CHANGED));
        }
        tenantPrivateAccountService.incrementAllPermVersions(tenantId);
        this.eventPublisher.publishEvent(ClientVersionChanges.permissions(tenantId));
    }

    /**
     * 整理租户授权编号。
     * 排除无效值并去重，避免重复建立授权关系。
     */
    private Set<Long> sanitizeIds(List<Long> ids) {
        // 未提供编号时返回空的去重集合
        if (CollectionUtils.isEmpty(ids)) {
            return new HashSet<>();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 判断租户许可是否过期。
     * 将授权到期日期与当前时间比较。
     */
    private boolean isExpired(java.util.Date expirationDate) {
        return expirationDate != null && expirationDate.before(new java.util.Date());
    }

    /**
     * 使指定租户的账号下线。
     * 读取该租户有效账号并发布限定范围的下线事件。
     */
    private void offlineTenantUsers(Long tenantId, OfflineReason reason) {
        Set<Long> userIds = tenantPrivateAccountService.listActiveUserIds(tenantId);

        // 仅在租户下存在目标用户时发布下线通知
        if (!CollectionUtils.isEmpty(userIds)) {
            eventPublisher.publishEvent(new UserOfflineEvent(this, tenantId, userIds, reason));
        }
    }
}

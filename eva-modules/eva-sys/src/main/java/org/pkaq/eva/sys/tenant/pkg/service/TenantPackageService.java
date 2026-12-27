package org.pkaq.eva.sys.tenant.pkg.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.role.mapper.RoleResourceMapper;
import org.pkaq.eva.sys.tenant.mapper.TenantAuthorizationMapper;
import org.pkaq.eva.sys.tenant.pkg.bo.TenantPackageAoeBo;
import org.pkaq.eva.sys.tenant.pkg.bo.TenantPackageQueryBo;
import org.pkaq.eva.sys.tenant.pkg.convert.TenantPackageConvert;
import org.pkaq.eva.sys.tenant.pkg.entity.TenantPackageEntity;
import org.pkaq.eva.sys.tenant.pkg.entity.TenantPackageResourceEntity;
import org.pkaq.eva.sys.tenant.pkg.mapper.TenantPackageMapper;
import org.pkaq.eva.sys.tenant.pkg.mapper.TenantPackageResourceMapper;
import org.pkaq.eva.sys.tenant.pkg.vo.TenantPackageVo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 租户套餐服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
public class TenantPackageService {
    // 租户套餐数据访问接口
    private final TenantPackageMapper tenantPackageMapper;

    // 套餐与资源关联数据访问接口
    private final TenantPackageResourceMapper tenantPackageResourceMapper;

    // 角色与资源授权关系数据访问接口
    private final RoleResourceMapper roleResourceMapper;

    // 租户角色和套餐授权数据访问接口
    private final TenantAuthorizationMapper tenantAuthorizationMapper;

    // 业务数据与持久化模型转换器
    private final TenantPackageConvert convert;

    /**
     * 分页查询租户套餐。
     * 按管理条件筛选可见的套餐配置。
     *
     * @param queryBo 查询参数
     * @return 套餐分页数据
     */
    public IPage<TenantPackageVo> list(TenantPackageQueryBo queryBo) {
        TenantPackageQueryBo safeQueryBo = queryBo == null ? new TenantPackageQueryBo() : queryBo;
        Page<TenantPackageEntity> page = new Page<>(safeQueryBo.getPageNo(), safeQueryBo.getPageSize());
        return this.tenantPackageMapper.selectPage(page, new LambdaQueryWrapper<TenantPackageEntity>()
                        .like(StringUtils.hasText(safeQueryBo.getCode()), TenantPackageEntity::getCode, safeQueryBo.getCode())
                        .like(StringUtils.hasText(safeQueryBo.getName()), TenantPackageEntity::getName, safeQueryBo.getName())
                        .orderByDesc(TenantPackageEntity::getUtcModify))
                .convert(this.convert::entityToVo);
    }

    /**
     * 查询租户套餐详情。
     * 按编号读取套餐及其资源选择。
     *
     * @param id 套餐ID
     * @return 套餐详情
     */
    public TenantPackageVo get(Long id) {
        TenantPackageEntity entity = this.tenantPackageMapper.selectById(id);

        // 租户套餐不存在时终止详情查询
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        TenantPackageVo vo = this.convert.entityToVo(entity);
        vo.setResourceIds(this.tenantPackageResourceMapper.selectAuthorizedResourceIds(id));
        return vo;
    }

    /**
     * 校验套餐编码或名称是否重复。
     * 按套餐标识检查是否与其他记录冲突。
     *
     * @param bo 套餐参数
     * @return true 表示已存在
     */
    public boolean checkUnique(TenantPackageAoeBo bo) {
        // 没有提供套餐编码或名称时跳过查重
        if (bo == null || (!StringUtils.hasText(bo.getCode()) && !StringUtils.hasText(bo.getName()))) {
            return false;
        }
        return checkUnique(bo.getId(), bo.getCode(), bo.getName());
    }

    /**
     * 新增或编辑租户套餐。
     * 核对基本信息及资源范围后同步关联配置。
     *
     * @param bo 套餐参数
     */
    @Transactional(rollbackFor = Exception.class)
    public void edit(TenantPackageAoeBo bo) {
        // 维护租户套餐需要完整的编码和名称
        if (bo == null || !StringUtils.hasText(bo.getCode()) || !StringUtils.hasText(bo.getName())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        // 套餐编码或名称已占用时拒绝保存
        if (checkUnique(bo.getId(), bo.getCode(), bo.getName())) {
            CommonCodes.DUPLICATE_CODE_ERROR.newException();
            return;
        }

        // 编辑前核实原套餐是否允许修改
        if (bo.getId() != null && bo.getId() != 0L) {
            ensurePackageEditable(this.tenantPackageMapper.selectById(bo.getId()));
        }
        Set<Long> resourceIds = sanitizeIds(bo.getResourceIds());
        ensureResourcesValid(resourceIds);

        TenantPackageEntity entity = this.convert.boToEntity(bo);
        entity.setCode(bo.getCode().trim());
        entity.setName(bo.getName().trim());
        entity.setFrozen(resolveFrozen(bo.getFrozen()));
        this.tenantPackageMapper.insertOrUpdate(entity);

        syncResources(entity.getId(), resourceIds);
    }

    /**
     * 删除租户套餐。
     * 检查是否可编辑以及是否仍被租户使用。
     *
     * @param ids 套餐ID集合
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Set<Long> ids) {
        // 没有选中租户套餐时跳过删除
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }
        ensurePackagesEditable(ids);

        // 仍有生效授权的套餐禁止删除
        if (this.tenantAuthorizationMapper.countActivePackageGrants(ids) > 0) {
            SysCodes.RESOURCE_USED.newException();
            return;
        }
        this.tenantPackageResourceMapper.delete(new LambdaQueryWrapper<TenantPackageResourceEntity>()
                .in(TenantPackageResourceEntity::getPackageId, ids));
        this.tenantPackageMapper.deleteByIds(ids);
    }

    /**
     * 切换套餐冻结状态。
     * 核对内置保护和现有引用后应用锁定设置。
     *
     * @param ids 套餐ID集合
     */
    @Transactional(rollbackFor = Exception.class)
    public void switchFrozen(SingleArray<Long> ids) {
        // 切换租户套餐状态前必须提供目标租户套餐
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }

        // 逐条检查所选租户套餐是否允许切换状态
        for (Long id : ids.getParam()) {
            TenantPackageEntity entity = this.tenantPackageMapper.selectById(id);

            // 跳过不存在或只读的租户套餐
            if (entity == null || entity.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }
            FrozenEnumm target = entity.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN
                    : FrozenEnumm.FROZEN;
            this.tenantPackageMapper.update(null, new LambdaUpdateWrapper<TenantPackageEntity>()
                    .eq(TenantPackageEntity::getId, id)
                    .set(TenantPackageEntity::getFrozen, target));
        }
    }

    /**
     * 核验套餐唯一性。
     * 按套餐标识检查是否与其他记录冲突。
     */
    private boolean checkUnique(Long id, String code, String name) {
        String safeCode = !StringUtils.hasText(code) ? null : code.trim();
        String safeName = !StringUtils.hasText(name) ? null : name.trim();
        return this.tenantPackageMapper.selectCount(new LambdaQueryWrapper<TenantPackageEntity>()
                .and(w -> {
                    // 按非空套餐编码检查是否重复
                    if (StringUtils.hasText(safeCode)) {
                        w.eq(TenantPackageEntity::getCode, safeCode);
                    }

                    // 套餐编码和名称任一冲突均视为重复
                    if (StringUtils.hasText(safeCode) && StringUtils.hasText(safeName)) {
                        w.or();
                    }

                    // 按非空套餐名称检查是否重名
                    if (StringUtils.hasText(safeName)) {
                        w.eq(TenantPackageEntity::getName, safeName);
                    }
                })
                .ne(id != null && id != 0L, TenantPackageEntity::getId, id)) > 0;
    }

    /**
     * 更新套餐内资源。
     * 按本次提交的有效资源维护套餐关联。
     */
    private void syncResources(Long packageId, Set<Long> resourceIds) {
        this.tenantPackageResourceMapper.delete(new LambdaQueryWrapper<TenantPackageResourceEntity>()
                .eq(TenantPackageResourceEntity::getPackageId, packageId));

        // 逐项建立套餐与允许资源的关联
        for (Long resourceId : resourceIds) {
            TenantPackageResourceEntity entity = new TenantPackageResourceEntity();
            entity.setPackageId(packageId);
            entity.setResourceId(resourceId);
            this.tenantPackageResourceMapper.insert(entity);
        }
    }

    /**
     * 校验套餐资源选择。
     * 拒绝引用无效或不存在的模块资源。
     */
    private void ensureResourcesValid(Set<Long> resourceIds) {
        // 清空资源时无需核验新资源编号
        if (CollectionUtils.isEmpty(resourceIds)) {
            return;
        }
        Set<Long> validIds = this.roleResourceMapper.selectValidResourceIds(resourceIds);

        // 存在无效资源时拒绝本次租户套餐授权
        if (validIds == null || validIds.size() != resourceIds.size()) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 整理套餐资源编号。
     * 剔除空值并合并重复选择。
     */
    private Set<Long> sanitizeIds(java.util.List<Long> ids) {
        // 未提供编号时返回空的去重集合
        if (CollectionUtils.isEmpty(ids)) {
            return new HashSet<>();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 确定套餐锁定状态。
     * 处理新增默认值及编辑时的原有状态。
     */
    private FrozenEnumm resolveFrozen(Integer code) {
        // 未指定套餐状态时默认启用
        if (code == null) {
            return FrozenEnumm.UN_FROZEN;
        }

        // 按编码查找对应的套餐状态
        for (FrozenEnumm item : FrozenEnumm.values()) {
            // 找到匹配编码后返回对应状态
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return FrozenEnumm.UN_FROZEN;
    }

    /**
     * 校验整批套餐。
     * 变更前确认所有目标均可维护。
     */
    private void ensurePackagesEditable(Set<Long> ids) {
        long readOnlyCount = this.tenantPackageMapper.selectCount(new LambdaQueryWrapper<TenantPackageEntity>()
                .in(TenantPackageEntity::getId, ids)
                .eq(TenantPackageEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 本批包含只读租户套餐时禁止修改
        if (readOnlyCount > 0) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 校验单项套餐。
     * 只读配置不得被普通维护操作更改。
     */
    private void ensurePackageEditable(TenantPackageEntity entity) {
        // 套餐不存在时拒绝维护
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException();
            return;
        }

        // 禁止修改只读租户套餐
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }
}

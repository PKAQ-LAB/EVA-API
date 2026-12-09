package org.pkaq.sys.tenant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.constant.PlatformCapabilities;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.mybatis.tenant.TargetTenantExecutor;
import org.pkaq.core.mybatis.util.TreeHelper;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.pkaq.sys.organization.bo.OrganizationQueryBo;
import org.pkaq.sys.organization.convert.OrganizationConvert;
import org.pkaq.sys.organization.mapper.OrganizationMapper;
import org.pkaq.sys.organization.vo.OrganizationListVo;
import org.pkaq.sys.role.convert.RoleConvert;
import org.pkaq.sys.role.entity.RoleEntity;
import org.pkaq.sys.role.mapper.RoleMapper;
import org.pkaq.sys.role.vo.RoleListVo;
import org.pkaq.sys.tenant.entity.TenantEntity;
import org.pkaq.sys.tenant.mapper.TenantMapper;
import org.pkaq.sys.tenant.vo.PlatformTenantOptionVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 平台管理员跨租户只读查看服务。
 *
 * @author PKAQ
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva", name = "mode", havingValue = "platform")
public class PlatformTenantInspectService {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 租户数据访问接口
    private final TenantMapper tenantMapper;

    // 组织数据访问接口
    private final OrganizationMapper organizationMapper;

    // 组织模型转换器
    private final OrganizationConvert organizationConvert;

    // 角色数据访问接口
    private final RoleMapper roleMapper;

    // 角色模型转换器
    private final RoleConvert roleConvert;

    // 目标租户独立数据库模式执行器
    private final TargetTenantExecutor targetTenantExecutor;

    /**
     * 查询当前可查看的有效租户选项。
     * 核实平台操作人身份后筛选可用租户。
     */
    @Transactional(readOnly = true)
    public List<PlatformTenantOptionVo> listTenantOptions() {
        assertPlatformInspector();
        Date now = new Date();
        return this.tenantMapper.selectList(new LambdaQueryWrapper<TenantEntity>()
                        .ne(TenantEntity::getFrozen, FrozenEnumm.FROZEN)
                        .and(wrapper -> wrapper.isNull(TenantEntity::getExpirationDate)
                                .or().gt(TenantEntity::getExpirationDate, now))
                        .orderByAsc(TenantEntity::getName)
                        .orderByAsc(TenantEntity::getId))
                .stream()
                .map(tenant -> new PlatformTenantOptionVo(tenant.getId(), tenant.getCode(), tenant.getName()))
                .toList();
    }

    /**
     * 查询指定租户的组织树。
     * 核对目标租户后在其私有数据范围执行查询。
     */
    @Transactional(readOnly = true)
    public Collection<OrganizationListVo> listOrganizations(Long targetTenantId) {
        assertTargetTenantAvailable(targetTenantId);
        return this.targetTenantExecutor.execute(targetTenantId, () -> {
            List<OrganizationListVo> organizations = this.organizationConvert.entityToListVo(
                    this.organizationMapper.selectOrgMapList(new OrganizationQueryBo()));
            return TreeHelper.buildTree(organizations);
        });
    }

    /**
     * 查询指定租户的角色列表。
     * 限制在平台可查看的目标租户内执行角色查询。
     */
    @Transactional(readOnly = true)
    public List<RoleListVo> listRoles(Long targetTenantId) {
        assertTargetTenantAvailable(targetTenantId);
        return this.targetTenantExecutor.execute(targetTenantId, () -> this.roleConvert.toListVo(
                this.roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
                        .orderByAsc(RoleEntity::getSort)
                        .orderByAsc(RoleEntity::getId))));
    }

    /**
     * 核实目标租户可供查看。
     * 先校验平台身份，再检查目标编号和租户可用性。
     */
    private void assertTargetTenantAvailable(Long targetTenantId) {
        assertPlatformInspector();

        // 跨租户查看必须明确指定有效的业务租户
        if (targetTenantId == null || targetTenantId <= 0L) {
            throw new SecurityException("目标租户非法");
        }
        TenantEntity tenant = this.tenantMapper.selectById(targetTenantId);
        boolean unavailable = tenant == null
                || tenant.getFrozen() == FrozenEnumm.FROZEN
                || tenant.getExpirationDate() != null && !tenant.getExpirationDate().after(new Date());

        // 目标租户不可用时禁止平台代查
        if (unavailable) {
            throw new SecurityException("目标租户不可用");
        }
    }

    /**
     * 限制跨租户查看入口。
     * 仅允许部署策略认可的可信平台管理身份。
     */
    private void assertPlatformInspector() {
        ThreadUser user = ThreadUserHelper.getCurrentUserOrNull();
        boolean allowed = evaConfig.isPlatformMode()
                && user != null
                && Objects.equals(user.getTenantId(), 0L)
                && ThreadUserHelper.hasCapability(PlatformCapabilities.TENANT_INSPECT);

        // 仅具备平台查看资格的身份允许跨租户读取
        if (!allowed) {
            throw new SecurityException("无平台跨租户查看权限");
        }
    }
}

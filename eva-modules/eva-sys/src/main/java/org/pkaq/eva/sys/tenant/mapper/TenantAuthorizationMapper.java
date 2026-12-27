package org.pkaq.eva.sys.tenant.mapper;

import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

/**
 * 租户角色与套餐授权 Mapper。
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface TenantAuthorizationMapper {
    /**
     * 撤回租户模板角色。
     * 清理指定租户已建立的角色授权关系。
     */
    void revokeRoleGrants(@Param("tenantId") Long tenantId, @Param("roleIds") Set<Long> roleIds);

    /**
     * 分配租户模板角色。
     * 按选中角色建立租户授权来源。
     */
    void grantRoles(@Param("tenantId") Long tenantId, @Param("roleIds") Set<Long> roleIds);

    /**
     * 撤回租户套餐。
     * 清理该租户原有套餐授权关系。
     */
    void revokePackageGrants(@Param("tenantId") Long tenantId, @Param("packageIds") Set<Long> packageIds);

    /**
     * 分配租户套餐。
     * 将可用套餐与目标租户关联。
     */
    void grantPackages(@Param("tenantId") Long tenantId, @Param("packageIds") Set<Long> packageIds);

    /**
     * 清空待重算的租户资源。
     * 限定租户编号移除原有资源集合。
     */
    void clearTenantResources(@Param("tenantId") Long tenantId);

    /**
     * 按授权来源重算租户资源。
     * 合并模板角色和套餐中的有效资源并去重写入。
     */
    void insertDerivedTenantResources(@Param("tenantId") Long tenantId);

    /**
     * 读取租户已授角色。
     * 查询现有模板角色编号供授权回显。
     */
    Set<Long> selectGrantedRoleIds(@Param("tenantId") Long tenantId);

    /**
     * 读取租户已授套餐。
     * 查询现有套餐编号供授权回显。
     */
    Set<Long> selectGrantedPackageIds(@Param("tenantId") Long tenantId);

    /**
     * 统计套餐的有效引用。
     * 确认仍有多少租户使用目标套餐。
     */
    long countActivePackageGrants(@Param("packageIds") Set<Long> packageIds);

    /**
     * 找出不可用模板角色。
     * 比对请求中的角色集合与有效平台配置。
     */
    List<Long> selectInvalidTemplateRoleIds(@Param("roleIds") Set<Long> roleIds);

    /**
     * 找出不可用套餐。
     * 筛出未能匹配有效套餐的提交编号。
     */
    List<Long> selectInvalidPackageIds(@Param("packageIds") Set<Long> packageIds);

    /**
     * 准备租户管理角色。
     * 按租户确认管理员角色存在并补齐所需配置。
     */
    void ensureTenantAdminRole(@Param("tenantId") Long tenantId);

    /**
     * 关联租户管理员。
     * 建立管理员账号和对应管理角色的关系。
     */
    void bindTenantAdminRole(@Param("tenantId") Long tenantId);

    /**
     * 重置管理角色的资源。
     * 在重新生成授权前清除原有管理员资源关系。
     */
    void clearTenantAdminResources(@Param("tenantId") Long tenantId);

    /**
     * 同步管理角色资源范围。
     * 以租户获授的有效资源作为管理员权限上限。
     */
    void refreshTenantAdminResources(@Param("tenantId") Long tenantId);
}

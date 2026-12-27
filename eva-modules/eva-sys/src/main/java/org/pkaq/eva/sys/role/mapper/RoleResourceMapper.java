package org.pkaq.eva.sys.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.pkaq.eva.core.annotation.Ignore;
import org.pkaq.eva.sys.module.entity.ModuleResources;
import org.pkaq.eva.sys.role.bo.RoleResourceRefBo;
import org.pkaq.eva.sys.role.entity.RoleResourceEntity;
import org.springframework.stereotype.Repository;

/**
 * 角色模块关系Mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
@Ignore
public interface RoleResourceMapper extends BaseMapper<RoleResourceEntity> {

    /**
     * 获取已选择且为叶子节点的模块
     * 为授权树读取模块及其资源关系。
     *
     * @param bo 参数
     * @return 模块列表
     */
    List<RoleResourceEntity> roleModuleList(@Param("entity") RoleResourceRefBo bo);

    /**
     * 查询资源并对该角色已拥有的资源打标记
     * 按角色编号加载当前授权记录。
     *
     * @param roleId 角色ID
     * @return 资源列表
     */
    List<ModuleResources> listGrantedResource(Long roleId);

    /**
     * 仅从当前租户 schema 查询用户经本地角色获得的资源ID。
     * 关联用户角色和资源授权，取得资源编号集合。
     *
     * @param userId 用户ID
     * @return 资源ID集合
     */
    Set<Long> selectResourceIdsByUserId(@Param("userId") Long userId);

    /**
     * 从当前 schema 查询指定资源详情；schema 模式下必须由 core 执行器调用。
     * 按提交编号加载接口路径和操作信息。
     *
     * @param resourceIds 资源ID集合
     * @return 资源详情
     */
    List<ModuleResources> selectResourcesByIds(@Param("resourceIds") Set<Long> resourceIds);

    /**
     * 删除权限中失效的引用关系
     * 移除已经无法关联有效目标的授权关系。
     *
     * @param moduleId 模块ID
     */
    void purgeBrokenRoleResourceRefs(@Param("moduleId") Long moduleId);

    /**
     * 删除指定资源的角色授权关系
     * 按资源编号批量处理对应角色关系。
     *
     * @param resourceIds 资源ID集合
     * @return 影响行数
     */
    int deleteByResourceIds(@Param("resourceIds") Set<Long> resourceIds);

    /**
     * 删除授权的资源
     * 定位所属模块的资源并清理相关角色引用。
     *
     * @param ids 模块ID集合
     * @return 影响行数
     */
    int deleteByModuleIds(@Param("moduleIds") Set<Long> ids);

    /**
     * 查询引用指定资源的角色。
     * 按资源集合反查当前授权角色。
     *
     * @param resourceIds 资源ID集合
     * @return 角色ID集合
     */
    Set<Long> selectRoleIdsByResourceIds(@Param("resourceIds") Set<Long> resourceIds);

    /**
     * 查询引用指定模块资源的角色。
     * 按模块所属资源定位需要更新的角色。
     *
     * @param moduleIds 模块ID集合
     * @return 角色ID集合
     */
    Set<Long> selectRoleIdsByModuleIds(@Param("moduleIds") Set<Long> moduleIds);

    /**
     * 查询仍然有效的资源ID。
     * 仅返回当前仍可用于授权的有效编号。
     *
     * @param resourceIds 资源ID集合
     * @return 有效资源ID集合
     */
    Set<Long> selectValidResourceIds(@Param("resourceIds") Set<Long> resourceIds);
}

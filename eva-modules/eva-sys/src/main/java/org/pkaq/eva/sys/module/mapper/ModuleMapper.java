package org.pkaq.eva.sys.module.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.pkaq.eva.core.annotation.Ignore;
import org.pkaq.eva.sys.module.bo.ModuleQueryBo;
import org.pkaq.eva.sys.module.entity.ModuleEntity;
import org.springframework.stereotype.Repository;

/**
 * 模块管理module
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface ModuleMapper extends BaseMapper<ModuleEntity> {


    /**
     * 查询用户拥有权限的模块树
     * 读取角色或用户已取得的模块配置。
     *
     * @param condition
     * @param module
     * @param roleNames
     * @return
     */
    @Ignore
    List<ModuleEntity> listGrantedModule(@Param("condition") String condition,
                                         @Param("module") ModuleEntity module,
                                         @Param("roleNames") String[] roleNames);

    /**
     * 查询所有符合条件的树
     * 按业务条件读取构建模块树需要的节点。
     *
     * @param module 符合条件的List
     * @return 符合查询条件的List
     */
    List<ModuleEntity> listModule(@Param("module") ModuleQueryBo module);

    /**
     * 根据parentID查询子节点数据
     * 按上级编号读取所属的下级节点。
     *
     * @param id parentID
     * @return 符合条件的List
     */
    List<ModuleEntity> listChildren(Long id);

    /**
     * 根据用户id查询用户拥有的权限模块列表
     * 通过用户角色和授权关系还原模块访问范围。
     *
     * @param userId 用户id
     * @return 符合条件的List
     */
    @Ignore
    List<ModuleEntity> getRoleModuleByUserId(Long userId);

    /**
     * 根据子节点ID查询父节点信息
     * 按当前节点编号取得父模块信息。
     *
     * @param id 子节点ID
     * @return 父节点实体类
     */
    ModuleEntity getParentById(Long id);

    /**
     * 根据子节点ID查询同级节点数量（包含自身）
     * 为删除或移动后重算叶子状态提供依据。
     *
     * @param id 子节点ID
     * @return 同级节点数量
     */
    int countPrantLeaf(Long id);


    /**
     * 根据parentID查询最大的排序值
     * 按上级编号限定模块排序范围。
     *
     * @param id parentID
     */
    Integer listOrder(@Param("pid") Long id);

    /**
     * 根据id禁用子节点
     * 按层级范围调整后代的可用状态。
     */
    void disableChild(@Param("id") Long id);

    /**
     * 查询匹配的模块编号。
     * 提取符合条件的标识供后续关联操作。
     */
    ModuleEntity selectId(@Param("id") Long id);

    /**
     * 刷新子节点名称
     * 父模块改名后刷新对应下级的显示信息。
     */
    void updateChildParentName(@Param("newPathName") String newPathName, @Param("oldPathName") String oldPathName,
                               @Param("newPathId") String newPathId, @Param("oldPathId") String oldPathId,
                               @Param("name") String name, @Param("id") String id);

    /**
     * 查询当前用户拥有得所有角色包含的资源合集
     * 依据授权关系查询可用菜单记录。
     *
     * @param uid
     * @return
     */
    @MapKey("id")
    Map<Long, ModuleEntity> listGrantedModules(long uid);

    /**
     * 按资源定位模块。
     * 批量查找资源所属菜单，避免逐条回查。
     */
    @MapKey("id")
    Map<Long, ModuleEntity> listModulesByResourceIds(@Param("resourceIds") Set<Long> resourceIds);

    /**
     * 读取模块层级关系。
     * 提取节点标识与父子关系用于构造模块索引。
     */
    @MapKey("id")
    Map<Long, ModuleEntity> selectModuleMapList(@Param("bo") ModuleQueryBo bo);

    /**
     * 刷新树的path
     * 迁移节点后同步更新关联后代路径。
     *
     * @param oldPath
     * @param oldPathLength
     * @param newPath
     */
    void refreshPath(@Param("oldPath") String oldPath,
                     @Param("oldPathLength") int oldPathLength,
                     @Param("newPath") String newPath);

    /**
     * 更新节点排序（仅在同一父节点下生效）
     * 按节点编号保存排序结果。
     *
     * @param id      被拖拽的节点 id
     * @param pid     该节点的父 id；根节点之间排序时传 0
     * @param oldSort 拖拽前的 sort 值
     * @param newSort 拖拽后的 sort 值
     */
    void updateSort(@Param("id") Long id,
                    @Param("pid") Long pid,
                    @Param("oldSort") Integer oldSort,
                    @Param("newSort") Integer newSort);

    /**
     * 级联冻结/解锁：自身 + 所有子孙
     * 在目标节点及其后代范围应用锁定调整。
     *
     * @param id     被操作的节点 id
     * @param path   该节点的 path（用于锚定子孙节点）
     * @param frozen 目标 frozen 值（0 = 解锁，1 = 冻结）
     */
    void cascadeFrozen(@Param("id") Long id,
                       @Param("path") String path,
                       @Param("frozen") Integer frozen);
}

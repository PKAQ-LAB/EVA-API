package org.pkaq.eva.sys.organization.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.pkaq.eva.sys.organization.bo.OrganizationQueryBo;
import org.pkaq.eva.sys.organization.entity.OrganizationEntity;
import org.springframework.stereotype.Repository;

/**
 * 组织管理 Mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface OrganizationMapper extends BaseMapper<OrganizationEntity> {

    /**
     * 树形查询（含 parentName 回填，按 pid + sort 排序）
     * 按查询范围加载生成树形索引所需的基础数据。
     */
    List<OrganizationEntity> selectOrgMapList(@Param("q") OrganizationQueryBo queryBo);

    /**
     * 取指定父节点下当前最大 sort（用于新增节点 sort = max + 1）
     * 以父节点作为排序范围，供新增和迁移时计算位置。
     */
    Integer listOrder(@Param("pid") Long pid);

    /**
     * 同级拖拽排序（仅在相同 pid 下生效）。根节点之间排序时 pid = 0。
     * 更新目标编号对应的显示次序。
     */
    void updateSort(@Param("id") Long id,
                    @Param("pid") Long pid,
                    @Param("oldSort") Integer oldSort,
                    @Param("newSort") Integer newSort);

    /**
     * 级联冻结 / 解锁：自身 + 所有 path 以本节点 path 为前缀的子孙
     * 按层级范围将锁定设置应用到相关下级。
     */
    void cascadeFrozen(@Param("id") Long id,
                       @Param("path") String path,
                       @Param("frozen") Integer frozen);

    /**
     * 移动节点后刷新所有子孙 path 前缀
     * 节点换上级后替换原有路径前缀，保留下级相对层级。
     */
    void refreshPath(@Param("oldPath") String oldPath,
                     @Param("oldPathLength") int oldPathLength,
                     @Param("newPath") String newPath);
}

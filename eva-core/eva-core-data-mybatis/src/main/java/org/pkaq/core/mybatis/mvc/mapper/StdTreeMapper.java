package org.pkaq.core.mybatis.mvc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.pkaq.core.mybatis.mvc.entity.StdTreeEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 字典管理mapper
 *
 * @author S.PKAQ
 */
@Mapper
@Repository
public interface StdTreeMapper<T> extends BaseMapper<T> {

    /**
     * 更改状态
     * 按节点标识更新目标状态。
     *
     * @param entity
     */
    void changeStatus(T entity);

    /**
     * 刷新子节点的上级节点名称
     * 将上级名称的变更传播到关联子节点。
     *
     * @param name
     * @param id
     */
    void updateChildParentName(String name, Long id);

    /**
     * 刷新子节点的路径
     * 父节点位置变化后同步维护子树的路径信息。
     *
     * @param entity
     * @param origin
     */
    void updateChildPathInfo(T entity, T origin);

    /**
     * 子节点个数
     * 按 StdTreeMapper.countPrantLeaf 对应的映射语句绑定参数并访问数据库。
     *
     * @param pid
     * @return
     */
    int countPrantLeaf(Long pid);

    /**
     * 查询子节点
     * 按父节点标识查找下级节点。
     *
     * @param id
     * @param <T>
     * @return
     */
    <T extends StdTreeEntity> T listChildren(String id);

    /**
     * 根据id查询父节点
     * 从节点关系中定位指定记录的上级。
     *
     * @param orgId
     * @param <T>
     * @return
     */
    <T extends StdTreeEntity> T getParentById(Long orgId);

    /**
     * 加载树结构
     * 按 StdTreeMapper.listTree 对应的映射语句绑定参数并访问数据库。
     *
     * @param entity
     * @param <T>
     * @return
     */
    <T extends StdTreeEntity> List<T> listTree(T entity);
}
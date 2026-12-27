package org.pkaq.eva.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.DelEnumm;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.core.util.collection.CollUtils;
import org.pkaq.eva.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.eva.mybatis.mvc.mapper.StdTreeMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * service 基类
 * 抛出exception异常时 回滚事务
 * 定义一些公用的查询
 *
 * @author S.PKAQ
 */
public abstract class StdTreeService<M extends StdTreeMapper<T>, T extends StdTreeEntity> {
    // 主记录数据访问接口
    @Autowired
    public M mapper;

    /**
     * 查询结构树
     * 将 mapper.listTree 的结果作为本次调用的返回值。
     *
     * @return
     */
    public List<T> lisTree(T entity) {
        return this.mapper.listTree(entity);
    }

    /**
     * 保存树节点。
     * 依据节点是否已有主键选择新增或更新路径。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void merge(T entity) {
        // 没有节点主键时进入新增流程
        if (entity.getId() == null) {
            this.mapper.insert(entity);
        } else {
            this.mapper.updateById(entity);
        }
    }

    /**
     * 根据ID批量删除
     * 根据目标节点和下级关系检查删除条件。
     *
     * @param ids
     * @return
     */
    public Response<?> delete(Set<String> ids) {
        Response<?> response = null;
        // 检查是否存在子节点，存在子节点不允许删除
        LambdaQueryWrapper<T> oew = Wrappers.lambdaQuery();
        oew.in(T::getPid, ids);

        List<T> leafList = this.mapper.selectList(oew);

        // 存在关联叶节点时先处理其删除约束
        if (!CollectionUtils.isEmpty(leafList)) {
            List<Object> list = CollUtils.getFieldValues(leafList, "parentName");
            String name = CollUtils.join(list, ",");
            response = new Response().failure(CommonCodes.CHILD_EXIST, name);
        } else {
            this.mapper.deleteByIds(ids);
            response = new Response().success();
        }

        return response;
    }

    /**
     * 新增/编辑一条信息
     * 比对旧节点与新上级，维护节点路径及父级的叶子状态。
     *
     * @param entity 要 新增/编辑 的对象
     */
    public void edit(T entity) {
        Long orgId = entity.getId();
        // 获取上级节点
        Long pid = entity.getPid();

        // 非根节点需要从上级继承路径信息
        if (null != pid && pid != 0) {
            // 查询新父节点信息
            T parent = this.get(pid);
            // 设置当前节点信息
            String parentPath = entity.getPath() + "/" + entity.getId();
            entity.setPath(parentPath);

        } else {
            // 父节点为空, 根节点 设置为非叶子\
            pid = null;

            // 已有节点沿用自身编号补齐路径
            if (null != entity.getId() && entity.getId() != 0) {
                entity.setPath(entity.getId() + "");
            }
            entity.setPid(pid);
            entity.setIsleaf(false);
        }

        // 检查原父节点是否还存在子节点 不存在设置leaf为false
        T orginNode = this.mapper.getParentById(orgId);

        // 如果更换了父节点 重新确定原父节点的 leaf属性，以及所修改节点的orders属性
        if (null != orginNode && !Objects.equals(pid, orginNode.getPid())) {
            int brothers = this.mapper.countPrantLeaf(orgId) - 1;

            // 原父级没有其他子项时恢复叶节点状态
            if (brothers < 1) {
                orginNode.setIsleaf(true);
                this.update(orginNode);
            }
        }
        //如果是新增且orders属性为空则设置orders属性
        T oldOrgin = null;

        // 新增节点时单独准备同级定位条件
        if (null == entity.getId() || entity.getId() == 0) {
            LambdaQueryWrapper<T> orderQuery = new LambdaQueryWrapper<>();
            orderQuery.eq(T::getPid, pid);
            orderQuery.eq(T::getDeleted, DelEnumm.UN_DELETED);

            entity.setSort((double) this.mapper.selectCount(orderQuery));
        } else {
            oldOrgin = this.mapper.selectById(orgId);
        }
        this.merge(entity);

        //新增
        if (null == oldOrgin) {
            //设置path路径 把path路径加上自己本身

            this.mapper.updateById(entity);
        } else {
            //刷新子节点相关数据
            this.refreshChild(entity, oldOrgin);
        }
        // 保存完重新查询一遍列表数据
    }

    // 父节点信息有修改 刷新子节点相关数据
    /**
     * 刷新子节点。
     * 在父节点信息变化后刷新受影响的下级节点。
     */
    public void refreshChild(T entity, T origin) {
        // 刷新子节点名称
        this.mapper.updateChildParentName(entity.getName(), entity.getId());
        // TODO 刷新所有子节点的 path_name 和 path
        this.mapper.updateChildPathInfo(entity, origin);
    }

    /**
     * 根据ID更新
     * 结合变更前的节点信息决定是否刷新下级数据。
     *
     * @param entity
     */
    public void update(T entity) {
        // 检查是否存在叶子节点，存在 返回叶子节点名称 终止删除
        this.mapper.updateById(entity);
    }

    /**
     * 根据ID获取一条
     * 将 mapper.selectById 的结果作为本次调用的返回值。
     *
     * @param id ID
     * @return
     */
    public T get(Long id) {
        return this.mapper.selectById(id);
    }

    /**
     * 交换两个orders值
     * 以相邻节点的排序值调整展示顺序。
     *
     * @param entity 进行交换的两个实体
     */
    public void swtich(T[] entity) {
        // 逐个处理需要切换状态的组织节点
        for (T org : entity) {
            this.mapper.updateById(org);
        }
    }

    /**
     * 切换可用状态 - 级联操作
     * 按节点标识更新目标状态。
     *
     * @param entity
     */
    public void changeStatus(T entity) {
        this.mapper.changeStatus(entity);
    }

    /**
     * 统计编码与当前树节点冲突的记录数。
     * 用具体节点映射精确匹配编码，编辑时排除自身，避免实体默认模糊查询干扰判重。
     */
    public Long count(T entity) {
        @SuppressWarnings("unchecked")
        Class<T> nodeType = (Class<T>) entity.getClass();
        Long id = entity.getId();
        var query = Wrappers.lambdaQuery(nodeType)
                .eq(T::getCode, entity.getCode())
                .ne(null != id && 0L != id, T::getId, id);

        return this.mapper.selectCount(query);
    }
}

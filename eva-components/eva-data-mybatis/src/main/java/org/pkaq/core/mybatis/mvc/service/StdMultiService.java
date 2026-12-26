package org.pkaq.core.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.pkaq.core.mybatis.mvc.entity.StdLineEntity;
import org.pkaq.core.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.core.mybatis.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Set;

/**
 * service 基类
 * 抛出exception异常时 回滚事务
 * 定义一些公用的查询
 *
 * @author S.PKAQ
 */
public abstract class StdMultiService<M extends BaseMapper<T>,
        L extends BaseMapper<S>,
        T extends StdMultiEntity<S>,
        S extends StdLineEntity> {
    // 主记录数据访问接口
    @Autowired
    public M mapper;

    // 明细数据访问接口
    @Autowired
    public L lineMapper;

    /**
     * 通用根据ID查询
     * 先定位主记录，再按关联主键读取明细。
     *
     * @param id id
     * @return 实体类对象
     */
    public T getById(String id) {
        T main = this.mapper.selectById(id);
        LambdaQueryWrapper<S> q = Wrappers.lambdaQuery();
        q.eq(S::getMainId, id);

        // 主记录不存在时无需再加载明细
        if (null == main) return null;

        List<S> line = this.lineMapper.selectList(q);
        main.setLines(line);

        return main;
    }

    /**
     * 根据条件获取一条记录
     * 找到唯一主记录后再组装所属明细。
     *
     * @param entity
     * @return
     */
    public T getByEntity(T entity) {
        T main = this.mapper.selectOne(Wrappers.lambdaQuery(entity));
        LambdaQueryWrapper<S> q = Wrappers.lambdaQuery();
        q.eq(S::getMainId, main.getId());

        // 未命中主表记录时不组装从表数据
        if (null == main) return null;

        List<S> line = this.lineMapper.selectList(q);
        main.setLines(line);

        return main;
    }

    /**
     * 获取主表明细
     * 以主记录编号读取主表数据。
     *
     * @param id
     * @return
     */
    public T getMain(String id) {
        return this.mapper.selectById(id);
    }

    /**
     * 查询子表数据
     * 按主记录标识取回所属明细行。
     *
     * @param mainId
     * @return
     */
    public List<S> getLine(String mainId) {
        LambdaQueryWrapper<S> q = Wrappers.lambdaQuery();
        q.eq(S::getMainId, mainId);
        return this.lineMapper.selectList(q);
    }

    /**
     * 合并保存,如果不存在id执行插入,存在ID执行更新
     * 按主键区分新增和更新，再处理关联明细行。
     *
     * @param entity 实体类对象
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void merge(T entity) {
        long id = entity.getId();
        // 校验code唯一性

        // 新增主记录时先分配供明细引用的主键
        if (0 == id) {
            // 保存主表
            long mainId = IdWorker.getId();

            entity.setId(mainId);
            this.mapper.insert(entity);

            // 保存子表
            if (!CollectionUtils.isEmpty(entity.getLines())) {
                entity.getLines().forEach(item -> {
                    item.setMainId(mainId);
                    lineMapper.insert(item);
                });
            }
        } else {
            this.mapper.updateById(entity);

            // 更新子表， 先删除再插入
            if (!CollectionUtils.isEmpty(entity.getLines())) {
                LambdaQueryWrapper<S> deleteWrapper = Wrappers.lambdaQuery();
                deleteWrapper.eq(S::getMainId, id);
                this.lineMapper.delete(deleteWrapper);

                entity.getLines().forEach(item -> {
                    item.setMainId(id);
                    lineMapper.insert(item);
                });
            }
        }
    }

    /**
     * 查询所有
     * 按实体字段构造主表的筛选条件。
     *
     * @param entity 要进行查询的实体类
     * @return 返回结果
     */
    public List<T> list(T entity) {
        LambdaQueryWrapper<T> q = Wrappers.lambdaQuery(entity);
        return this.mapper.selectList(q);
    }


    /**
     * 按分页查询
     * 按请求中的过滤条件与分页参数获取本页记录。
     *
     * @param entity 目标实体类
     * @param page   当前页码
     * @param size   分页条数
     * @return 分页模型类
     */
    public IPage<T> listPage(T entity, Integer page, Integer size) {
        page = null != page ? page : 1;
        size = null != size ? size : 30;

        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        wrapper.orderByDesc(T::getUtcCreate);

        PageResult<T> pagination = new PageResult<>(page, size);

        return this.mapper.selectPage(pagination, wrapper);
    }

    /**
     * 通用分页查询
     * 按请求中的过滤条件与分页参数获取本页记录。
     *
     * @param entity 目标实体类
     * @param page   当前页码
     * @return 分页模型类
     */
    public IPage<T> listPage(T entity, Integer page) {
        page = null != page ? page : 1;
        // 查询条件
        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        wrapper.orderByDesc(T::getUtcModify);
        // 分页条件
        PageResult<T> pagination = new PageResult<>(page, 30);
        return this.mapper.selectPage(pagination, wrapper);
    }

    /**
     * 通用删除
     * 按主键集合限定主记录及关联明细的删除范围。
     *
     * @param param
     * @return
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void delete(Set<String> param) {
        // 先删除子表 再删除主表
        LambdaQueryWrapper<S> lineWrapper = Wrappers.lambdaQuery();
        lineWrapper.in(S::getMainId, param);
        this.lineMapper.delete(lineWrapper);

        this.mapper.deleteByIds(param);
    }


}

package org.pkaq.core.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import org.pkaq.core.mybatis.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * service 基类
 * 抛出exception异常时 回滚事务
 * 定义一些公用的查询
 *
 * @author S.PKAQ
 */
public abstract class StdActiveService<M extends BaseMapper<T>, T extends Model> {
    // 主记录数据访问接口
    @Autowired
    protected M mapper;

    /**
     * 通用根据ID查询
     * 将 mapper.selectById 的结果作为本次调用的返回值。
     *
     * @param id id
     * @return 实体类对象
     */
    public T getById(String id) {
        return this.mapper.selectById(id);
    }

    /**
     * 查询符合条件得记录条数
     * 按给定的实体条件向数据层请求记录总数。
     *
     * @param entity
     */
    public void selectCount(T entity) {
        Wrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        entity.selectCount(wrapper);
    }

    /**
     * 根据条件获取一条记录
     * 将查询条件绑定到映射器的单条查询入口。
     *
     * @param entity
     */
    public void getByEntity(T entity) {
        Wrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        entity.selectOne(wrapper);
    }

    /**
     * 合并保存,如果不存在id执行插入,存在ID执行更新
     * 由映射器根据主键决定执行插入还是更新。
     *
     * @param entity 实体类对象
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void merge(T entity) {
        entity.insertOrUpdate();
    }

    /**
     * 查询所有
     * 用查询对象构造条件并按指定字段降序排列。
     *
     * @param entity 要进行查询的实体类
     * @return 返回结果
     */
    protected List<T> list(T entity) {
        QueryWrapper<T> wrapper = Wrappers.query(entity);
        wrapper.orderByDesc("UTC_MODIFY");

        return entity.selectList(wrapper);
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

        QueryWrapper<T> wrapper = Wrappers.query(entity);
        wrapper.orderByDesc("UTC_MODIFY");

        PageResult<T> pagination = new PageResult<>(page, size);

        return entity.selectPage(pagination, wrapper);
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
        QueryWrapper<T> wrapper = Wrappers.query(entity);
        wrapper.orderByDesc("UTC_MODIFY");

        // 分页条件
        PageResult<T> pagination = new PageResult<>(page, 30);

        return entity.selectPage(pagination, wrapper);
    }

    /**
     * 通用删除
     * 将目标主键集合提交给映射器一次处理。
     *
     * @param param
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void delete(Set<String> param) {
        this.mapper.deleteByIds(param);
    }
}

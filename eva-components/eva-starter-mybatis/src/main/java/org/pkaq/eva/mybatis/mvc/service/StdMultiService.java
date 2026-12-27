package org.pkaq.eva.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.reflect.GenericTypeUtils;
import java.util.List;
import java.util.Set;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.mybatis.mvc.entity.StdLineEntity;
import org.pkaq.eva.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.eva.mybatis.util.PageResult;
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
        return withLines(getMain(id));
    }

    /**
     * 根据条件获取一条记录
     * 找到唯一主记录后再组装所属明细。
     *
     * @param entity
     * @return
     */
    public T getByEntity(T entity) {
        return withLines(this.mapper.selectOne(Wrappers.lambdaQuery(entity)));
    }

    /**
     * 装配主记录对应的明细。
     * 按数据库返回的主键查询，避免把接口字符串直接与数值列比较。
     */
    private T withLines(T main) {
        // 未命中主表记录时不组装从表数据
        if (null == main) {
            return null;
        }

        LambdaQueryWrapper<S> query = lineQuery().eq(S::getMainId, main.getId());
        main.setLines(this.lineMapper.selectList(query));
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
        return this.mapper.selectById(parseId(id));
    }

    /**
     * 查询子表数据
     * 按主记录标识取回所属明细行。
     *
     * @param mainId
     * @return
     */
    public List<S> getLine(String mainId) {
        return this.lineMapper.selectList(lineQuery().eq(S::getMainId, parseId(mainId)));
    }

    /**
     * 合并保存,如果不存在id执行插入,存在ID执行更新
     * 按主键区分新增和更新，再处理关联明细行。
     *
     * @param entity 实体类对象
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void merge(T entity) {
        Long id = entity.getId();
        boolean inserting = null == id || 0L == id;

        // 新增主记录时先分配供明细引用的主键
        if (inserting) {
            entity.setId(IdWorker.getId());
        }
        int affected = inserting ? this.mapper.insert(entity) : this.mapper.updateById(entity);

        // 主记录不存在、版本冲突或不可写时，不能继续替换原有明细。
        if (1 != affected) {
            CommonCodes.OPERATE_FAILED.newException();
        }

        // 空明细沿用只保存主记录的约定
        if (CollectionUtils.isEmpty(entity.getLines())) {
            return;
        }

        // 仅在替换已有单据明细时清理原记录
        if (!inserting) {
            this.lineMapper.delete(lineQuery().eq(S::getMainId, id));
        }

        // 新增和编辑都使用保存后的主键关联明细
        for (S line : entity.getLines()) {
            line.setMainId(entity.getId());

            // 任一明细未能落库，回滚整张单据。
            if (1 != this.lineMapper.insert(line)) {
                CommonCodes.OPERATE_FAILED.newException();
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
        // 空集合不能作为批量删除条件。
        if (CollectionUtils.isEmpty(param)) {
            CommonCodes.NULL_ID.newException();
        }
        Set<?> submitted = param;
        List<Long> ids = submitted.stream().map(value -> parseId(String.valueOf(value))).distinct().toList();
        this.lineMapper.delete(lineQuery().in(S::getMainId, ids));
        this.mapper.deleteByIds(ids);
    }

    /**
     * 为当前单据创建明细查询条件。
     * 泛型方法引用只能定位到抽象明细基类，必须指定业务明细类型才能加载实际映射。
     */
    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<S> lineQuery() {
        Class<?>[] types = GenericTypeUtils.resolveTypeArguments(getClass(), StdMultiService.class);
        return Wrappers.lambdaQuery((Class<S>) types[3]);
    }

    /**
     * 转换接口提交的主键。
     * 主表和明细关联均使用长整型，非法编号统一返回参数错误。
     */
    private Long parseId(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new BizException(CommonCodes.PARAM_ERROR, exception);
        }
    }
}

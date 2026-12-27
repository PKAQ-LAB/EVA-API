package org.pkaq.eva.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.Bo;
import org.pkaq.eva.core.mvc.bo.IdCodeBo;
import org.pkaq.eva.core.mvc.bo.PageBo;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.bo.StdBo;
import org.pkaq.eva.core.mvc.convert.Convert;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.mybatis.mvc.entity.StdEntity;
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
public abstract class StdService<M extends BaseMapper<T>, T extends StdEntity> {
    // 主记录数据访问接口
    @Autowired
    protected M mapper;

    // 业务数据与持久化模型转换器
    @Autowired(required = false)
    protected Convert convert;

    /**
     * 切换锁定状态
     * 按目标状态变更记录的可用性。
     *
     * @param ids
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void switchFrozen(SingleArray<Long> ids) {
        // 更新状态前检查目标编号集合
        if (null == ids || ids.getParam() == null) {
            CommonCodes.PARAM_ERROR.newException();
        }

        UpdateWrapper<T> updateWrapper = new UpdateWrapper<>();
        updateWrapper
                .in("id", Objects.requireNonNull(ids).getParam())
                .setSql("frozen = abs(frozen - 1)")
                .ne("frozen", -1);

        this.mapper.update(updateWrapper);
    }

    /**
     * 校验编码唯一性
     * 使用唯一性条件查找与本次操作冲突的记录。
     */
    public boolean isUnique(IdCodeBo idCodeBo) {
        // 唯一性校验需要明确本次操作的记录标识
        if (null == idCodeBo || idCodeBo.getId() == null) {
            CommonCodes.PARAM_ERROR.newException();
        }

        QueryWrapper<T> wrapper = new QueryWrapper<>();
        wrapper.eq("code", idCodeBo.getCode());

        // 编辑时排除记录自身，避免原编码与自身冲突
        if (null != idCodeBo.getId() && 0 != idCodeBo.getId()) {
            wrapper.ne("id", idCodeBo.getId());
        }
        return this.mapper.selectCount(wrapper) > 0;
    }

    /**
     * 通用根据ID查询
     * 校验主键并查询记录，缺失时按业务错误处理。
     */
    public <V extends Vo> V get(Long id) {
        // 拒绝用占位编号查询详情
        if (0 == id) {
            CommonCodes.PARAM_ERROR.newException();
        }

        var entity = this.mapper.selectById(id);

        // 未查到目标记录时返回明确的业务错误
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
        }

        return this.convert.toVo(entity);
    }

    /**
     * 根据条件获取一条记录
     */

    /**
     * 按主键读取业务详情。
     * 校验主键并查询记录，缺失时按业务错误处理。
     */
    protected T get(T entity) {
        // 缺少查询对象时不执行统计
        if (null == entity) {
            CommonCodes.PARAM_ERROR.newException();
        }

        Wrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        var e = this.mapper.selectOne(wrapper);

        // 目标不存在时阻止继续合并
        if (e == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(entity.getId());
        }
        return e;
    }

    /**
     * 查询符合条件得记录条数
     * 根据查询对象构造过滤条件后获取匹配数量。
     */
    protected Long count(T entity) {
        Wrapper<T> wrapper = Wrappers.lambdaQuery(entity);
        return this.mapper.selectCount(wrapper);
    }


    /**
     * 合并保存,如果不存在id执行插入,存在ID执行更新
     * 核对实体后由映射器选择插入或更新。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    protected void merge(T entity) {
        // 拒绝在没有业务对象时保存
        if (null == entity) {
            CommonCodes.PARAM_ERROR.newException();
        }
        this.mapper.insertOrUpdate(entity);
    }

    /**
     * 新增/编辑一条信息
     */

    /**
     * 保存业务表单。
     * 校验输入并将其映射为持久化对象后执行合并。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void edit(Bo bo) {
        // 编辑请求必须包含有效的输入对象
        if (null == bo) {
            CommonCodes.PARAM_ERROR.newException();
        }
        T entity = this.convert.fromBo(bo);
        this.mapper.insertOrUpdate(entity);
    }

    /**
     * 新增/编辑一条信息,校验code唯一性
     */

    /**
     * 保存具有唯一编码的记录。
     * 保存前检查业务编码是否与已有记录冲突。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void editUniqueCode(StdBo bo) {
        // 校验编码前先检查编辑参数
        if (null == bo) {
            CommonCodes.PARAM_ERROR.newException();
        }

        var codeCheck = new IdCodeBo();
        codeCheck.setCode(Objects.requireNonNull(bo).getCode());
        codeCheck.setId(bo.getId());


        // 发现重复业务编码时中止写入
        if (this.isUnique(codeCheck)) {
            CommonCodes.DUPLICATE_CODE_ERROR.newException();
        }

        T entity = this.convert.fromBo(bo);
        this.mapper.insertOrUpdate(entity);
    }

    /**
     * 查询所有
     * 对匹配记录应用默认的降序排列规则。
     */
    public List<T> list(T entity) {
        // 缺少过滤条件对象时拒绝直接执行列表查询
        if (null == entity) {
            CommonCodes.PARAM_ERROR.newException();
        }

        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery();
        wrapper.orderByDesc(T::getModifyBy);
        wrapper.setEntity(entity);

        return this.mapper.selectList(wrapper);
    }


    /**
     * 按分页查询
     * 按请求中的过滤条件与分页参数获取本页记录。
     */
    public <P extends PageBo> PageVo listPage(P page) {
        // 分页查询必须具备分页参数
        if (null == page) {
            CommonCodes.PARAM_ERROR.newException();
        }

        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery();
        T entity = this.convert.fromBo(page);

        wrapper.setEntity(entity);
        wrapper.orderByDesc(T::getUtcModify);

        PageResult<T> pagination = new PageResult<>(page.getPageNo(), page.getPageSize());
        return this.mapper.selectPage(pagination, wrapper).map(this.convert::toVo);
    }


    /**
     * 按分页查询
     * 按请求中的过滤条件与分页参数获取本页记录。
     */
    public PageResult<T> listPage(T entity, int pageNo, int pageSize) {
        // 分页查询需要明确的条件对象
        if (null == entity) {
            CommonCodes.PARAM_ERROR.newException();
        }


        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery();
        wrapper.setEntity(entity);
        wrapper.orderByDesc(T::getUtcModify);

        PageResult<T> pagination = new PageResult<>(pageNo, pageSize);
        return this.mapper.selectPage(pagination, wrapper);
    }

    /**
     * 通用删除
     * 检查删除参数后将目标编号交给映射器。
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void delete(Set<Long> param) {
        // 缺少目标编号时禁止发起批量删除
        if (CollectionUtils.isEmpty(param)) {
            CommonCodes.PARAM_ERROR.newException();
        }

        this.mapper.deleteByIds(param);
    }
}

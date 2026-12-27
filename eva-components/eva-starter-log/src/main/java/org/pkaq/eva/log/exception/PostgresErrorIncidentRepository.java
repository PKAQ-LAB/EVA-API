package org.pkaq.eva.log.exception;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.Date;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.mvc.bo.DateRangeBo;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.util.Snowflake;
import org.pkaq.eva.core.util.date.DatePatterns;
import org.pkaq.eva.core.util.date.DateUtils;
import org.pkaq.eva.log.base.ErrorIncident;
import org.pkaq.eva.log.base.ErrorIncidentRepository;
import org.pkaq.eva.log.exception.entity.ErrorIncidentEntity;
import org.pkaq.eva.log.exception.mapper.ErrorIncidentMapper;
import org.pkaq.eva.mybatis.log.LogQueryAccess;
import org.pkaq.eva.mybatis.util.PageResult;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

/**
 * PostgreSQL 错误事件存储实现。
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PostgresErrorIncidentRepository implements ErrorIncidentRepository {

    // 错误事件数据访问接口
    private final ErrorIncidentMapper errorIncidentMapper;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 分布式主键生成器
    private final Snowflake snowflake = new Snowflake();

    /**
     * 保存PostgreSQL错误异常事件。
     * 将事件数据交给日志存储实现持久化。
     */
    @Override
    public void save(ErrorIncident entity) {
        // 没有错误事件时跳过持久化
        if (entity == null) {
            return;
        }
        try {
            ErrorIncidentEntity postgresEntity = new ErrorIncidentEntity();
            BeanUtils.copyProperties(entity, postgresEntity);
            postgresEntity.setId(this.snowflake.nextId());
            this.errorIncidentMapper.upsert(postgresEntity);
        } catch (Exception exception) {
            // 错误日志持久化失败不得覆盖原始业务异常。
            log.error("保存错误日志失败, tenantId: {}, className: {}",
                    entity.getTenantId(), entity.getClassName(), exception);
        }
    }

    /**
     * 获取PostgreSQL错误异常事件。
     * 根据记录编号读取一条可访问的日志。
     */
    @Override
    public ErrorIncident get(String id) {
        LogQueryAccess.requireAll(evaConfig.getDataPermission().isEnable());
        QueryWrapper<ErrorIncidentEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("id", id);
        applyTenantFilter(wrapper);
        return this.errorIncidentMapper.selectOne(wrapper);
    }

    /**
     * 列出PostgreSQL错误异常事件。
     * 按检索范围筛选日志并返回当前页。
     */
    @Override
    public PageVo<? extends ErrorIncident> list(DateRangeBo dateRangeBo, int pageNo, int pageSize) {
        LogQueryAccess.requireAll(evaConfig.getDataPermission().isEnable());
        QueryWrapper<ErrorIncidentEntity> wrapper = new QueryWrapper<>();

        Date begin = dateRangeBo.getBegin();
        Date end = dateRangeBo.getEnd();

        // 未指定起始时间时使用默认检索窗口
        if (begin == null) {
            begin = DateUtils.addDay(new Date(), -7);
        }

        // 未指定截止时间时查询到当前时刻
        if (end == null) {
            end = new Date();
        } else {
            end = DateUtils.addDay(DateUtils.beginOfDay(end), 1);
        }

        wrapper.ge("request_time", DateUtils.format(begin, DatePatterns.NORM_DATETIME_PATTERN));

        // 默认截止点按实际请求时间限制查询
        if (dateRangeBo.getEnd() == null) {
            wrapper.le("request_time", DateUtils.format(end, DatePatterns.NORM_DATETIME_PATTERN));
        } else {
            wrapper.lt("request_time", DateUtils.format(end, DatePatterns.NORM_DATETIME_PATTERN));
        }
        wrapper.orderByDesc("last_occurred_at");

        applyTenantFilter(wrapper);

        PageResult<ErrorIncidentEntity> page = new PageResult<>(pageNo, pageSize);
        this.errorIncidentMapper.selectPage(page, wrapper);
        return page.map(Function.identity());
    }

    /**
     * 应用租户过滤。
     * 按已核准的租户范围限制日志查询。
     */
    private void applyTenantFilter(QueryWrapper<ErrorIncidentEntity> wrapper) {
        // 单体模式仅查询单体归属的异常记录
        if (this.evaConfig.isStandaloneMode()) {
            wrapper.eq("tenant_id", 0L);
            return;
        }
        CurrentUser currentUser = UserContext.currentOrNull();
        wrapper.eq("tenant_id", currentUser == null ? -1L : currentUser.getTenantId());
    }
}

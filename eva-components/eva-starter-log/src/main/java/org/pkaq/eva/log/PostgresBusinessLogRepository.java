package org.pkaq.eva.log;

import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.util.date.DatePatterns;
import org.pkaq.eva.core.util.date.DateUtils;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.pkaq.eva.log.base.BizLogEntity;
import org.pkaq.eva.log.base.BusinessLogRepository;
import org.pkaq.eva.log.bo.LogQueryBo;
import org.pkaq.eva.log.entity.MybatisBizLogEntity;
import org.pkaq.eva.log.mapper.BusinessLogMapper;
import org.pkaq.eva.mybatis.log.LogQueryAccess;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

/**
 * PostgreSQL 业务日志存储实现。
 *
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PostgresBusinessLogRepository implements BusinessLogRepository {

    // 业务日志数据访问接口
    private final BusinessLogMapper businessLogMapper;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 保存PostgreSQL业务日志。
     * 将事件数据交给日志存储实现持久化。
     */
    @Override
    public void save(BizLogEntity bizLogEntity) {
        // 没有业务事件时不写日志
        if (bizLogEntity == null) {
            return;
        }
        try {
            MybatisBizLogEntity mybatisBizLogEntity = new MybatisBizLogEntity();
            BeanUtils.copyProperties(bizLogEntity, mybatisBizLogEntity);
            this.businessLogMapper.insert(mybatisBizLogEntity);
        } catch (Exception exception) {
            // 审计日志写入失败不得破坏主业务，异常仍写入应用日志供监控告警。
            log.error("保存业务日志失败, tenantId: {}, userId: {}",
                    bizLogEntity.getTenantId(), bizLogEntity.getUserId(), exception);
        }
    }

    /**
     * 获取PostgreSQL业务日志。
     * 根据记录编号读取一条可访问的日志。
     */
    @Override
    public String get(String id) {
        LogQueryAccess.requireAll(evaConfig.getDataPermission().isEnable());
        try {
            MybatisBizLogEntity entity = this.businessLogMapper.selectLogById(
                    Long.valueOf(id), currentTenantId(null));
            return null != entity ? JsonUtil.toJson(entity) : "";
        } catch (NumberFormatException exception) {
            return "";
        }
    }

    /**
     * 列出PostgreSQL业务日志。
     * 按检索范围筛选日志并返回当前页。
     */
    @Override
    public Object list(LogQueryBo queryBo) {
        LogQueryAccess.requireAll(evaConfig.getDataPermission().isEnable());
        LogQueryBo safeQuery = queryBo == null ? new LogQueryBo() : queryBo;
        Date begin = safeQuery.getBegin();
        Date end = safeQuery.getEnd();
        boolean endExclusive = end != null;

        // 未提供起始时间时采用业务日志默认查询窗口
        if (null == begin) {
            begin = DateUtils.addDay(new Date(), -7);
        }

        // 没有截止时间时以当前时刻为上界
        if (null == end) {
            end = new Date();
        } else {
            // 按本地日历推进到次日零点，避免夏令时及数据库小数秒精度遗漏。
            end = DateUtils.addDay(DateUtils.beginOfDay(end), 1);
        }

        String beginText = DateUtils.format(begin, DatePatterns.NORM_DATETIME_PATTERN);
        String endText = DateUtils.format(end, DatePatterns.NORM_DATETIME_PATTERN);
        boolean includeArchived = !Boolean.FALSE.equals(safeQuery.getIncludeArchived());
        long pageNo = safeQuery.getPageNo();
        long pageSize = safeQuery.getPageSize();
        long offset = (pageNo - 1) * pageSize;
        Long tenantId = currentTenantId(safeQuery.getTargetTenantId());

        long total = this.businessLogMapper.countLogs(tenantId, beginText, endText, endExclusive,
                safeQuery.getOperator(), safeQuery.getOperateType(), safeQuery.getMCode(),
                safeQuery.getBId(), includeArchived);
        List<MybatisBizLogEntity> records = this.businessLogMapper.selectLogPage(
                tenantId, beginText, endText, endExclusive, safeQuery.getOperator(), safeQuery.getOperateType(),
                safeQuery.getMCode(), safeQuery.getBId(), includeArchived, offset, pageSize);

        PageVo<MybatisBizLogEntity> page = new PageVo<>();
        page.setRecords(records);
        page.setTotal(total);
        page.setCurrent(pageNo);
        page.setSize(pageSize);
        return page;
    }

    /**
     * 确定业务日志查询的目标租户。
     * 单体使用固定归属，平台身份按授权决定能否指定目标租户。
     */
    private Long currentTenantId(Long targetTenantId) {
        // 单体日志固定归属租户零
        if (evaConfig.isStandaloneMode()) {
            return 0L;
        }
        CurrentUser currentUser = UserContext.currentOrNull();

        // 仅允许符合平台身份条件的请求选择目标租户
        if (evaConfig.isPlatformMode() && UserContext.isPlatformAdmin()) {
            // 拒绝使用负数作为日志租户编号
            if (targetTenantId != null && targetTenantId < 0L) {
                throw new IllegalArgumentException("目标租户ID不能为负数");
            }
            return targetTenantId;
        }
        return currentUser == null ? -1L : currentUser.getTenantId();
    }
}

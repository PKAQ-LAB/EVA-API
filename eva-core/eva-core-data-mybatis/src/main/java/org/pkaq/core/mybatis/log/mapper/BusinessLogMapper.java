package org.pkaq.core.mybatis.log.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.pkaq.core.mybatis.log.entity.MybatisBizLogEntity;
import org.springframework.stereotype.Repository;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 负责业务日志的条件检索与分批归档。
 * @author PKAQ
 */
@Mapper
@Repository
public interface BusinessLogMapper extends BaseMapper<MybatisBizLogEntity> {

    /**
     * 根据编号查询日志。
     * 依据日志主键定位单条业务操作记录。
     */
    MybatisBizLogEntity selectLogById(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /**
     * 统计日志。
     * 以列表相同的过滤条件统计匹配记录总数。
     */
    long countLogs(@Param("tenantId") Long tenantId,
                   @Param("begin") String begin,
                   @Param("end") String end,
                   @Param("endExclusive") boolean endExclusive,
                   @Param("operator") String operator,
                   @Param("operateType") String operateType,
                   @Param("mCode") String mCode,
                   @Param("bId") String bId,
                   @Param("includeArchived") boolean includeArchived);

    /**
     * 查询日志分页。
     * 按检索条件和分页边界读取本页日志。
     */
    List<MybatisBizLogEntity> selectLogPage(@Param("tenantId") Long tenantId,
                                            @Param("begin") String begin,
                                            @Param("end") String end,
                                            @Param("endExclusive") boolean endExclusive,
                                            @Param("operator") String operator,
                                            @Param("operateType") String operateType,
                                            @Param("mCode") String mCode,
                                            @Param("bId") String bId,
                                            @Param("includeArchived") boolean includeArchived,
                                            @Param("offset") long offset,
                                            @Param("limit") long limit);

    /**
     * 尝试取得本轮归档锁。
     * 同一时刻只允许持锁的任务执行日志迁移。
     */
    boolean tryArchiveLock();

    /**
     * 归档到期的业务日志。
     * 按截止时间和批量上限选取本轮迁移的数据。
     */
    int archiveBefore(@Param("cutoff") String cutoff, @Param("batchSize") int batchSize);
}

package org.pkaq.core.auth.adapter.mybatis.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.pkaq.core.auth.audit.bo.LoginLogQueryBo;
import org.pkaq.core.auth.adapter.mybatis.audit.entity.LoginLogEntity;

/**
 * 登录日志Mapper
 *
 * @author PKAQ
 */
@Mapper
public interface LoginLogMapper extends BaseMapper<LoginLogEntity> {
    /**
     * 固定授权范围内的历史详情。
     * 按日志主键定位历史记录，保留事件发生时的账号和姓名。
     */
    @SelectProvider(type = LoginLogSqlProvider.class, method = "detail")
    LoginLogEntity selectHistoryDetail(@Param("id") Long id);

    /**
     * 固定授权范围内的历史分页及同范围总数。
     * 组合租户范围、账号、姓名、结果和时间条件，不回查当前档案。
     */
    @SelectProvider(type = LoginLogSqlProvider.class, method = "page")
    IPage<LoginLogEntity> selectHistoryPage(IPage<LoginLogEntity> page, @Param("query") LoginLogQueryBo query);

    /**
     * 在日志写入窗口内，按租户、账号 ID 和会话标识读取登录时的姓名。
     * 按租户、账号和会话定位登录日志，保留登录时的姓名快照。
     */
    @SelectProvider(type = LoginLogSqlProvider.class, method = "sessionUserName")
    String getSessionUserName(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                              @Param("sessionId") String sessionId);

    /**
     * 系统风险识别的设备计数。
     * 在同一租户和账号下查找该设备以往的登录记录。
     */
    @SelectProvider(type = LoginLogSqlProvider.class, method = "riskCount")
    Long selectRiskDeviceCount(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                              @Param("fingerprint") String fingerprint);

    /**
     * 系统风险识别的最近登录。
     * 读取当前事件前的最近一次成功记录，供风险比对。
     */
    @SelectProvider(type = LoginLogSqlProvider.class, method = "riskLast")
    LoginLogEntity selectRiskLastLogin(@Param("tenantId") Long tenantId, @Param("userId") Long userId);
}

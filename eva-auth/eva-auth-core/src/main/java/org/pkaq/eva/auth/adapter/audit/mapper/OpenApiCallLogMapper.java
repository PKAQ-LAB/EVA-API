package org.pkaq.eva.auth.adapter.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.pkaq.eva.auth.adapter.audit.entity.OpenApiCallLogEntity;

/**
 * OpenAPI调用日志 Mapper。
 *
 * @author PKAQ
 */
@Mapper
public interface OpenApiCallLogMapper extends BaseMapper<OpenApiCallLogEntity> {
}

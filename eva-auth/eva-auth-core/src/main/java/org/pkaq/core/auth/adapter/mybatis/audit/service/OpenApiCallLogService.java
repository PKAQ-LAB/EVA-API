package org.pkaq.core.auth.adapter.mybatis.audit.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.adapter.mybatis.audit.entity.OpenApiCallLogEntity;
import org.pkaq.core.auth.adapter.mybatis.audit.mapper.OpenApiCallLogMapper;
import org.pkaq.core.auth.audit.openapi.bo.OpenApiCallLogQueryBo;
import org.pkaq.core.auth.audit.openapi.vo.OpenApiCallLogVo;
import org.pkaq.core.auth.spi.model.AppCredentialSnapshot;
import org.pkaq.web.core.client.ClientInfoResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * OpenAPI调用日志服务。
 *
 * @author PKAQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpenApiCallLogService implements org.pkaq.core.auth.spi.IOpenApiAudit {
    private static final int MAX_APP_KEY_LENGTH = 100;
    private static final int MAX_APP_NAME_LENGTH = 100;
    private static final int MAX_PATH_LENGTH = 500;
    private static final int MAX_METHOD_LENGTH = 16;
    private static final int MAX_IP_LENGTH = 64;
    private static final int MAX_ERROR_LENGTH = 500;

    // 开放接口调用日志数据访问接口
    private final OpenApiCallLogMapper openApiCallLogMapper;

    // 客户端设备与来源解析器
    private final ClientInfoResolver clientInfoResolver;

    // 审计日志读取权限校验器
    private final OpenApiAuditReadAccess readAccess;

    /**
     * 根据ID查询调用日志。
     * 通过集中审计权限检查后按日志编号读取记录。
     *
     * @param id 日志ID
     * @return 调用日志
     */
    public OpenApiCallLogVo get(Long id) {
        return readAccess.read("/monitor/log/openapi/get/" + id,
                () -> toVo(this.openApiCallLogMapper.selectById(id)));
    }

    /**
     * 分页查询调用日志。
     * 先核实管理员资格，再按筛选条件取得分页结果。
     *
     * @param queryBo 查询参数
     * @return 调用日志分页数据
     */
    public IPage<OpenApiCallLogVo> list(OpenApiCallLogQueryBo queryBo) {
        return readAccess.read("/monitor/log/openapi/list", () -> listAuthorized(queryBo));
    }

    /**
     * 生成授权范围内的调用日志页。
     * 应用查询条件和排序，并逐条转换为展示对象。
     */
    private IPage<OpenApiCallLogVo> listAuthorized(OpenApiCallLogQueryBo queryBo) {
        OpenApiCallLogQueryBo safeQueryBo = queryBo == null ? new OpenApiCallLogQueryBo() : queryBo;
        Page<OpenApiCallLogEntity> page = new Page<>(safeQueryBo.getPageNo(), safeQueryBo.getPageSize());
        return this.openApiCallLogMapper.selectPage(page, Wrappers.<OpenApiCallLogEntity>lambdaQuery()
                        .like(StringUtils.hasText(safeQueryBo.getAppKey()),
                                OpenApiCallLogEntity::getAppKey, safeQueryBo.getAppKey())
                        .like(StringUtils.hasText(safeQueryBo.getAppName()),
                                OpenApiCallLogEntity::getAppName, safeQueryBo.getAppName())
                        .like(StringUtils.hasText(safeQueryBo.getRequestPath()),
                                OpenApiCallLogEntity::getRequestPath, safeQueryBo.getRequestPath())
                        .eq(safeQueryBo.getSuccess() != null,
                                OpenApiCallLogEntity::getSuccess, safeQueryBo.getSuccess())
                        .ge(safeQueryBo.getBegin() != null,
                                OpenApiCallLogEntity::getUtcCreate, safeQueryBo.getBegin())
                        .le(safeQueryBo.getEnd() != null,
                                OpenApiCallLogEntity::getUtcCreate, safeQueryBo.getEnd())
                        .orderByDesc(OpenApiCallLogEntity::getUtcCreate))
                .convert(this::toVo);
    }

    /**
     * 保存调用日志，失败时只记录告警，不影响接口主流程。
     * 整理凭据标识、请求信息和执行结果后写入审计记录。
     *
     * @param request 请求对象
     * @param credential AppKey凭证
     * @param requestPath 请求路径
     * @param startTime 开始纳秒时间
     * @param statusCode 响应状态码
     * @param errorMsg 错误信息
     */
    public void save(HttpServletRequest request,
                     AppCredentialSnapshot credential,
                     String requestPath,
                     long startTime,
                     int statusCode,
                     String errorMsg) {
        try {
            OpenApiCallLogEntity entity = new OpenApiCallLogEntity();
            entity.setAppKey(limit(credential == null ? null : credential.getAppKey(), MAX_APP_KEY_LENGTH));
            entity.setAppName(limit(credential == null ? null : credential.getAppName(), MAX_APP_NAME_LENGTH));
            entity.setRequestPath(limit(requestPath, MAX_PATH_LENGTH));
            entity.setRequestMethod(limit(request.getMethod(), MAX_METHOD_LENGTH));
            entity.setStatusCode(statusCode);
            entity.setSuccess(statusCode >= 200 && statusCode < 400 && !StringUtils.hasText(errorMsg));
            entity.setSpendTime((System.nanoTime() - startTime) / 1_000_000L);
            entity.setIp(limit(clientInfoResolver.resolve(request).ip(), MAX_IP_LENGTH));
            entity.setErrorMsg(limit(errorMsg, MAX_ERROR_LENGTH));
            entity.setUtcCreate(LocalDateTime.now());
            this.openApiCallLogMapper.insert(entity);
        } catch (Exception e) {
            log.warn("保存OpenAPI调用日志失败, path: {}", requestPath, e);
        }
    }

    /**
     * 限制调用日志字段长度。
     * 对超长内容按字段容量截断，保留空值。
     */
    private String limit(String value, int maxLength) {
        // 空值和未超长的日志字段保持原样
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    /**
     * 转换开放接口调用记录。
     * 把请求来源、接口标识与调用结果整理成对外展示字段。
     */
    private OpenApiCallLogVo toVo(OpenApiCallLogEntity entity) {
        // 查询不到日志时不构造详情
        if (entity == null) {
            return null;
        }
        OpenApiCallLogVo vo = new OpenApiCallLogVo();
        vo.setId(entity.getId());
        vo.setAppKey(entity.getAppKey());
        vo.setAppName(entity.getAppName());
        vo.setRequestPath(entity.getRequestPath());
        vo.setRequestMethod(entity.getRequestMethod());
        vo.setStatusCode(entity.getStatusCode());
        vo.setSuccess(entity.getSuccess());
        vo.setSpendTime(entity.getSpendTime());
        vo.setIp(entity.getIp());
        vo.setErrorMsg(entity.getErrorMsg());
        vo.setUtcCreate(entity.getUtcCreate());
        return vo;
    }
}

package org.pkaq.eva.sys.log.error.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Date;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.mvc.bo.DateRangeBo;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.core.util.date.DateUtils;
import org.pkaq.eva.log.base.ErrorIncidentRepository;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供系统错误日志的检索与详情查询入口。
 * @author PKAQ
 */
@RestController
@RequestMapping("/monitor/log/error")
@Tag(name = "错误日志")
@RequiredArgsConstructor
public class ErrorCtrl extends Ctrl {

    // 错误事件聚合仓库
    private final ErrorIncidentRepository errorIncidentRepository;

    /**
     * 获取单条日志详情。
     * 按日志标识读取对应事件的完整信息。
     */
    @GetMapping({"/get/{id}"})
    @Operation(summary = "根据id获取错误日志明细")
    public Response<Object> query(@Parameter(name = "id", description = "错误日志id")
                                  @PathVariable(name = "id") String id) {
        return Response.success(this.errorIncidentRepository.get(id));
    }

    /**
     * 分页检索日志。
     * 把筛选和分页参数交给当前日志服务处理。
     */
    @GetMapping("/list")
    @Operation(summary = "获取错误日志列表")
    public Response<?> list(@Parameter(name = "dateRange", description = "查询区间") DateRangeBo dateRange,
                            @Parameter(name = "pageNo", description = "页码") Integer pageNo,
                            @Parameter(name = "pageCount", description = "条数") Integer pageCount) {

        // 未提供起始时间时补齐默认的错误日志查询范围
        if (dateRange.getBegin() == null) {
            dateRange.setBegin(DateUtils.addDay(new Date(), -7));
        }
        // 保留未传结束日的语义，由Repository按当前时刻处理默认上界。

        return Response.success(this.errorIncidentRepository.list(
                dateRange,
                pageNo == null ? 1 : pageNo,
                pageCount == null ? 10 : pageCount
        ));
    }
}

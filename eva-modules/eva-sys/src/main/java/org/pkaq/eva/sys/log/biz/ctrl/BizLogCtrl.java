package org.pkaq.eva.sys.log.biz.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.base.BusinessLogRepository;
import org.pkaq.eva.log.bo.LogQueryBo;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务日志控制器
 *
 * @author PKAQ
 */
@RestController
@RequestMapping("/monitor/log/biz")
@Tag(name = "业务日志")
@RequiredArgsConstructor
public class BizLogCtrl extends Ctrl {
    // 业务日志读写仓库
    private final BusinessLogRepository businessLogRepository;

    /**
     * 根据id获取操作日志明细
     * 按日志标识读取对应事件的完整信息。
     */
    @GetMapping({"/get/{id}"})
    @Operation(description = "根据id获取操作日志明细")
    public Response<Object> query(@Parameter(name = "id", description = "操作日志id")
                                  @PathVariable(name = "id") String id) {
        return success(this.businessLogRepository.get(id));
    }

    /**
     * 获取日志列表
     * 把筛选和分页参数交给当前日志服务处理。
     */
    @GetMapping("/list")
    @Operation(description = "获取日志列表")
    public Response<Object> list(@Parameter(name = "query", description = "日志查询条件") LogQueryBo queryBo) {
        return Response.success(this.businessLogRepository.list(queryBo));
    }
}

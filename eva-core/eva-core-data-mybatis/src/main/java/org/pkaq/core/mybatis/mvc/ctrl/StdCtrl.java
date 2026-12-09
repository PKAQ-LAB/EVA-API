package org.pkaq.core.mybatis.mvc.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.Getter;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.log.annotation.BizLog;
import org.pkaq.core.log.base.BizLogCodes;
import org.pkaq.core.mvc.bo.IdCodeBo;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.mybatis.mvc.service.StdService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Controller 基类
 *
 * @author S.PKAQ
 */
@Getter
public abstract class StdCtrl<T extends StdService> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;

    /**
     * 校验 code 唯一性。
     * 以业务唯一键检查是否存在冲突记录。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验 code 唯一性")
    public Response<Object> checkUnique(@Parameter(name = "idCodeBo", description = "要进行校验的参数")
                                        @RequestBody IdCodeBo idCodeBo) {
        var exist = this.service.isUnique(idCodeBo);
        return exist ? failure(CommonCodes.DUPLICATE_CODE_ERROR) : success();
    }

    /**
     * 根据ID查询。
     * 根据请求条件定位记录，并将查询结果封装为详情响应。
     */
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID查询", description = "根据ID获取记录信息")
    @BizLog(operateType = BizLogCodes.QUERY, description = "根据 id 查询")
    public Response<Object> get(@Parameter(name = "id", description = "记录ID")
                                @PathVariable("id") long id) {
        return this.success(this.service.get(id));
    }

    /**
     * 删除记录。
     * 核对目标编号集合后批量删除记录。
     */
    @PostMapping("/del")
    @Operation(summary = "删除记录", description = "根据ID删除/批量删除记录")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除记录[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[记录ID]")
                                @RequestBody SingleArray<Long> ids) {

        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        this.service.delete(ids.getParam());
        return success();
    }

    /**
     * 锁定/解锁。
     * 根据提交的编号与目标状态切换记录的锁定标记。
     */
    @PostMapping("/switch")
    @Operation(summary = "锁定/解锁")
    @BizLog(operateType = BizLogCodes.EDIT, description = "切换状态[{0}]", args = {"param:0"})
    public Response<Object> change(@Parameter(name = "params", description = "[id]")
                                   @RequestBody SingleArray<Long> ids) {
        this.service.switchFrozen(ids);
        return success();
    }
}

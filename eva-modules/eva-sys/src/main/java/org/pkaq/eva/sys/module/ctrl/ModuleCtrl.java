package org.pkaq.eva.sys.module.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.mybatis.permission.PostScopeRead;
import org.pkaq.eva.sys.module.bo.ModuleAoeBo;
import org.pkaq.eva.sys.module.bo.ModuleFrozenBo;
import org.pkaq.eva.sys.module.bo.ModuleQueryBo;
import org.pkaq.eva.sys.module.bo.ModuleSortBo;
import org.pkaq.eva.sys.module.service.ModuleService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.*;

/**
 * 模块管理controller
 *
 * @author PKAQ
 */
@Tag(name = "模块管理")
@RestController
@RequestMapping("/sys/module")
@RequiredArgsConstructor
public class ModuleCtrl extends Ctrl {
    // 菜单模块管理服务
    private final ModuleService service;

    /**
     * 删除选定模块。
     * 将目标编号交给模块服务检查子节点和资源依赖。
     */
    @PostMapping("/del")
    @Operation(summary = "根据ID删除/批量删除记录")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了模块[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[记录ID]")
                                @RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.service.deleteModule(ids.getParam());

        return this.success();
    }

    /**
     * 保存模块设置。
     * 将模块基本信息和资源明细交由业务服务统一维护。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑记录")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了模块信息[{0}]", args = {"param:0"})
    public Response<Object> edit(@Parameter(name = "bo", description = "模块对象")
                                 @RequestBody ModuleAoeBo bo) {
        this.service.editModule(bo);
        return this.success();
    }

    /**
     * 检查模块标识是否重复。
     * 根据当前模块及目标值排除自身后查重。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验同级模块编码唯一性")
    public Response<Object> checkUnique(@RequestBody ModuleAoeBo bo) {
        return this.service.checkUnique(bo) ? this.failure() : this.success();
    }

    /**
     * 查看模块信息。
     * 按编号返回模块详情及资源配置。
     */
    @PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID获得模块")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了模块信息[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "记录ID")
                                @PathVariable("id") Long id) {
        return this.success(this.service.getModule(id));
    }

    /**
     * 查询模块树。
     * 按查询条件组织模块及其上下级关系。
     */
    @PostScopeRead
    @GetMapping({"/list"})
    @Operation(summary = "获取模块树 ")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了模块树[{0}]", args = {"param:0"})
    public Response<Object> list(@Parameter(name = "module", description = "{key: value}") ModuleQueryBo queryBo) {
        return success(this.service.list(queryBo, false));
    }

    /**
     * 调整模块顺序。
     * 将排序请求交给模块树维护逻辑。
     */
    @PostMapping("/sort")
    @Operation(summary = "同级拖拽排序")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "调整了模块顺序[{0}]", args = {"param:0"})
    public Response<Object> sort(@Parameter(name = "bo", description = "{id, oldSort, newSort}")
                                 @RequestBody ModuleSortBo bo) {
        this.service.sortModule(bo);
        return success();
    }

    /**
     * 变更模块可用状态。
     * 检查目标模块后调用锁定或解锁流程。
     */
    @PostMapping("/frozen")
    @Operation(summary = "设置冻结状态（级联子节点）")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "设置了模块冻结状态[{0}]", args = {"param:0"})
    public Response<Object> frozen(@Parameter(name = "bo", description = "{param:[模块Id], frozen:目标状态}")
                                   @RequestBody @Valid ModuleFrozenBo bo) {
        CommonCodes.NULL_ID.assertNotNull(bo.getParam());
        this.service.switchFrozen(bo);
        return success();
    }
}

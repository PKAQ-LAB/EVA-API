package org.pkaq.eva.sys.organization.ctrl;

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
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.organization.bo.OrganizationAoeBo;
import org.pkaq.eva.sys.organization.bo.OrganizationFrozenBo;
import org.pkaq.eva.sys.organization.bo.OrganizationQueryBo;
import org.pkaq.eva.sys.organization.bo.OrganizationSortBo;
import org.pkaq.eva.sys.organization.service.OrganizationService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

/**
 * 组织管理 Controller（树形）
 *
 * @author PKAQ
 */
@Tag(name = "组织管理")
@RestController
@RequestMapping("/sys/organization")
@RequiredArgsConstructor
public class OrganizationCtrl extends Ctrl {
    // 组织管理服务
    private final OrganizationService service;

    /**
     * 检查组织标识冲突。
     * 按输入条件查重，编辑时区分当前节点和其他节点。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验 code / name 在同一 pid 下是否唯一")
    public Response<Object> checkUnique(@Parameter(name = "bo", description = "组织唯一性校验参数")
                                        @RequestBody OrganizationAoeBo bo) {
        // 组织唯一性检查至少需要编码或名称
        if (!StringUtils.hasText(bo.getCode()) && !StringUtils.hasText(bo.getName())) {
            return failure(SysCodes.MISS_CODE_OR_NAME);
        }
        boolean exists = this.service.checkUnique(bo);
        return exists ? failure(SysCodes.ORG_CODE_EXIST) : success();
    }

    /**
     * 查询组织树。
     * 按筛选条件取得当前允许访问的组织节点。
     */
    @PostScopeRead
    @GetMapping("/list")
    @Operation(summary = "获取组织树")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了组织树[{0}]", args = {"param:0"})
    public Response<Object> list(@Parameter(name = "queryBo", description = "请求参数") OrganizationQueryBo queryBo) {
        return success(this.service.list(queryBo));
    }

    /**
     * 查看组织详情。
     * 按编号读取节点并转换为维护视图。
     */
    @PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据 ID 获取组织详情")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了组织信息[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "组织 ID")
                                @PathVariable("id") Long id) {
        return success(this.service.get(id));
    }

    /**
     * 保存组织节点。
     * 区分新增与编辑，处理上级、排序和层级路径。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增 / 编辑组织")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了组织信息[{0}]", args = {"param:0"})
    public Response<Object> edit(@Parameter(name = "bo", description = "组织对象")
                                 @RequestBody @Valid OrganizationAoeBo bo) {
        this.service.edit(bo);
        return success();
    }

    /**
     * 删除选中的组织。
     * 按编号集合进入树节点删除流程，避免误删其他层级。
     */
    @PostMapping("/del")
    @Operation(summary = "根据 ID 批量删除")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了组织[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[组织 ID]")
                                @RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.service.delete(ids.getParam());
        return success();
    }

    /**
     * 调整组织顺序。
     * 按本次排序结果更新相关节点的位置。
     */
    @PostMapping("/sort")
    @Operation(summary = "同级拖拽排序")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "调整了组织顺序[{0}]", args = {"param:0"})
    public Response<Object> sort(@Parameter(name = "bo", description = "{id, oldSort, newSort}")
                                 @RequestBody OrganizationSortBo bo) {
        this.service.sort(bo);
        return success();
    }

    /**
     * 切换组织锁定状态。
     * 校验节点是否允许维护，并处理相关下级的可用状态。
     */
    @PostMapping("/switch")
    @Operation(summary = "切换冻结状态（级联子节点）")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了组织冻结状态[{0}]", args = {"param:0"})
    public Response<Object> switchFrozen(@Parameter(name = "bo", description = "{param:[组织Id], frozen:目标状态}")
                                         @RequestBody @Valid OrganizationFrozenBo bo) {
        CommonCodes.NULL_ID.assertNotNull(bo.getParam());
        this.service.switchFrozen(bo);
        return success();
    }
}

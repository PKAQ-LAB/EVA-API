package org.pkaq.eva.sys.platform.tenant.ctrl;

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
import org.pkaq.eva.sys.tenant.pkg.bo.TenantPackageAoeBo;
import org.pkaq.eva.sys.tenant.pkg.bo.TenantPackageQueryBo;
import org.pkaq.eva.sys.tenant.pkg.service.TenantPackageService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户套餐管理控制器。
 *
 * @author PKAQ
 */
@Tag(name = "租户套餐管理")
@RestController
@RequestMapping("/sys/tenant/package")
@RequiredArgsConstructor
public class TenantPackageCtrl extends Ctrl {
    // 租户套餐维护服务
    private final TenantPackageService tenantPackageService;

    /**
     * 核验套餐唯一性。
     * 按套餐标识检查是否与其他记录冲突。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验套餐编码/名称唯一性")
    public Response<Object> checkUnique(@RequestBody TenantPackageAoeBo bo) {
        boolean exists = this.tenantPackageService.checkUnique(bo);
        return exists ? failure(CommonCodes.DUPLICATE_CODE_ERROR) : success();
    }

    /**
     * 查询授权套餐。
     * 按管理条件筛选可见的套餐配置。
     */
    @GetMapping("/list")
    @Operation(summary = "分页查询租户套餐")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了租户套餐列表[{0}]", args = {"param:0"})
    public Response<Object> list(TenantPackageQueryBo queryBo) {
        return success(this.tenantPackageService.list(queryBo));
    }

    /**
     * 查看授权套餐详情。
     * 按编号读取套餐及其资源选择。
     */
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID查询租户套餐")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了租户套餐详情[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "套餐ID")
                                @PathVariable("id") Long id) {
        return success(this.tenantPackageService.get(id));
    }

    /**
     * 保存授权套餐。
     * 核对基本信息及资源范围后同步关联配置。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑租户套餐")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了租户套餐[{0}]", args = {"param:0"})
    public Response<Object> edit(@RequestBody @Valid TenantPackageAoeBo bo) {
        this.tenantPackageService.edit(bo);
        return success();
    }

    /**
     * 提交套餐删除请求。
     * 将目标编号交由服务校验引用关系。
     */
    @PostMapping("/del")
    @Operation(summary = "批量删除租户套餐")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了租户套餐[{0}]", args = {"param:0"})
    public Response<Object> del(@RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.tenantPackageService.delete(ids.getParam());
        return success();
    }

    /**
     * 变更套餐可用性。
     * 核对内置保护和现有引用后应用锁定设置。
     */
    @PostMapping("/switch")
    @Operation(summary = "切换租户套餐冻结状态")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了租户套餐冻结状态[{0}]", args = {"param:0"})
    public Response<Object> switchFrozen(@RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.tenantPackageService.switchFrozen(ids);
        return success();
    }
}

package org.pkaq.eva.sys.platform.tenant.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.tenant.bo.TenantAoeBo;
import org.pkaq.eva.sys.tenant.bo.TenantCheckBo;
import org.pkaq.eva.sys.tenant.bo.TenantQueryBo;
import org.pkaq.eva.sys.tenant.service.TenantService;
import org.pkaq.eva.sys.tenant.vo.TenantDetailVo;
import org.pkaq.eva.sys.tenant.vo.TenantListVo;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户管理控制器
 *
 * @author PKAQ
 */
@Tag(name = "租户管理")
@RestController
@RequestMapping("/sys/tenant")
@RequiredArgsConstructor
public class TenantCtrl extends Ctrl {
    // 租户管理服务
    private final TenantService service;

    /**
     * 核验租户唯一性。
     * 排除当前记录后检查编码等租户标识是否已被占用。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验租户 code/name 唯一性")
    public Response<Object> checkUnique(@Parameter(name = "checkBo", description = "要进行校验的参数")
                                        @RequestBody TenantCheckBo checkBo) {
        // 租户判重至少提供名称或编码
        if (null == checkBo.getCode() && null == checkBo.getName()) {
            CommonCodes.PARAM_LOST.newException();
        }
        var exist = this.service.checkUnique(checkBo);

        // 发现冲突后按提交的字段返回明确的判重结果
        if (exist) {
            // 仅按编码检查时提示租户编码已存在
            if (!StringUtils.hasText(checkBo.getName())) {
                return failure(SysCodes.TENANT_CODE_ALREADY_EXIST);
            }
            // 仅按名称检查时提示租户名称已存在
            else if (!StringUtils.hasText(checkBo.getCode())) {
                return failure(SysCodes.TENANT_NAME_ALREADY_EXIST);
            } else {
                return failure(SysCodes.TENANT_CODE_OR_NAME_ALREADY_EXIST);
            }
        }
        return success();
    }

    /**
     * 创建或修改租户。
     * 校验授权期限和账号限额，维护租户资料及资源授权。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑记录")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了租户信息[{0}]", args = {"param:0"})
    public Response<Object> edit(@Parameter(name = "formdata", description = "租户对象")
                                 @RequestBody @Validated TenantAoeBo bo) {
        this.service.edit(bo);
        return this.success();
    }

    /**
     * 检索租户列表。
     * 按查询条件读取租户管理页面所需分页结果。
     */
    @GetMapping("/list")
    @Operation(summary = "根据条件查询列表数据")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了租户列表[{0}]", args = {"param:0"})
    public Response<PageVo<TenantListVo>> list(@Parameter(name = "queryBo", description = "请求参数")
                                               TenantQueryBo queryBo) {
        return success(this.service.listPage(queryBo));
    }

    /**
     * 读取租户授权详情。
     * 以租户编号查询现有配置，供编辑页回填。
     */
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID获得租户信息")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了租户信息[{0}]", args = {"param:0"})
    public Response<TenantDetailVo> getRole(@Parameter(name = "id", description = "记录ID")
                                            @PathVariable("id") Long id) {
        return this.success(this.service.get(id));
    }

    /**
     * 切换租户状态。
     * 按目标编号提交启用或冻结请求。
     */
    @PostMapping("/switch")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "调整了租户状态[{0}]", args = {"param:0"})
    @Operation(summary = "切换租户可用状态")
    public Response<Object> change(@RequestBody SingleArray<Long> ids) {
        this.service.switchFrozen(ids);
        return success();
    }

    /**
     * 提交租户删除请求。
     * 将选定租户交给受保护的删除流程处理。
     */
    @PostMapping("/del")
    @Operation(summary = "根据ID删除/批量删除记录")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了租户信息[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[记录ID]")
                                @RequestBody SingleArray<Long> ids) {
        // 参数非空校验
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.service.delete(ids.getParam());
        return this.success();
    }
}

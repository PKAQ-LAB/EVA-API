package org.pkaq.eva.sys.platform.tenant.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.sys.tenant.service.PlatformTenantInspectService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台跨租户只读查看控制器。
 *
 * @author PKAQ
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva", name = "mode", havingValue = "platform")
@RequestMapping("/sys/platform/tenants")
public class PlatformTenantInspectCtrl extends Ctrl {
    // 平台跨租户只读查询服务
    private final PlatformTenantInspectService service;

    /**
     * 查询可供切换的租户。
     * 返回平台查看页面所需的租户选项。
     */
    @GetMapping("/options")
    @Operation(summary = "查询可查看的租户选项")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了平台租户选项")
    public Response<Object> options() {
        return Response.success(this.service.listTenantOptions());
    }

    /**
     * 查看目标租户的组织。
     * 将明确指定的租户交给平台只读访问服务。
     */
    @GetMapping("/{tenantId}/organizations")
    @Operation(summary = "跨租户查询组织树")
    @BizLog(operateType = BizLogCodes.QUERY,
            description = "平台查看了目标租户组织[{0}]", args = {"param:0"})
    public Response<Object> organizations(@PathVariable Long tenantId) {
        return Response.success(this.service.listOrganizations(tenantId));
    }

    /**
     * 查看目标租户的角色。
     * 按选中的租户取得角色管理视图。
     */
    @GetMapping("/{tenantId}/roles")
    @Operation(summary = "跨租户查询角色列表")
    @BizLog(operateType = BizLogCodes.QUERY,
            description = "平台查看了目标租户角色[{0}]", args = {"param:0"})
    public Response<Object> roles(@PathVariable Long tenantId) {
        return Response.success(this.service.listRoles(tenantId));
    }
}

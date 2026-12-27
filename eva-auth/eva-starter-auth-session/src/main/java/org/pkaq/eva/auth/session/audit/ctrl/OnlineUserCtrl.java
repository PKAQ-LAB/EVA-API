package org.pkaq.eva.auth.session.audit.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.audit.vo.OnlineUserVo;
import org.pkaq.eva.auth.session.audit.service.OnlineUserService;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供在线会话查询和用户下线入口。
 * @author PKAQ
 */
@RestController
@RequestMapping("/monitor/log/online")
@Tag(name = "获取在线用户")
@RequiredArgsConstructor
public class OnlineUserCtrl extends Ctrl {
    // 在线用户会话管理服务
    private final OnlineUserService onlineUserService;

    /**
     * 查看在线设备。
     * 在允许访问的租户内列出有效登录及终端资料。
     */
    @GetMapping("/list")
    @Operation(description = "获取在线用户列表")
    public Response<java.util.List<OnlineUserVo>> list(
            @Parameter(name = "userId", description = "查询指定用户") Long userId,
            @Parameter(name = "targetTenantId", description = "平台管理员目标租户") Long targetTenantId) {
        return success(onlineUserService.list(userId, targetTenantId));
    }

    /**
     * 强制指定用户下线。
     * 按授权租户及用户编号交由会话服务撤销登录。
     */
    @PostMapping("/offline")
    @Operation(description = "踢掉一个用户")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "强制用户下线[{0}]", args = {"param:0"})
    public Response<Object> offlineUser(@RequestParam Long userId,
                                        @RequestParam(required = false) Long targetTenantId) {
        onlineUserService.offline(userId, targetTenantId);
        return success();
    }
}

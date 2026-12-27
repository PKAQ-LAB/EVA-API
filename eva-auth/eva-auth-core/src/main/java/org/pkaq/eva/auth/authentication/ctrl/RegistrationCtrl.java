package org.pkaq.eva.auth.authentication.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.auth.authentication.bo.RegistrationBo;
import org.pkaq.eva.auth.authentication.service.AbstractRegistrationService;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "自助注册", description = "独立模式普通账号注册，不自动登录")
@RestController
@RequiredArgsConstructor
public class RegistrationCtrl extends Ctrl {
    // 自助注册服务
    private final AbstractRegistrationService registrationService;

    @Operation(summary = "创建账号", description = "校验注册资格与账号资料，返回字符串账号编号")
    @PostMapping(value = "/auth/register", consumes = "application/json")
    public Response<String> register(@RequestBody RegistrationBo request) {
        return Response.success(registrationService.register(request));
    }
}

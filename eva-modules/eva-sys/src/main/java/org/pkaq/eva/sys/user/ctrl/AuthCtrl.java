package org.pkaq.eva.sys.user.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.dict.service.DictSnapshot;
import org.pkaq.eva.sys.dict.service.DictSourceException;
import org.pkaq.eva.sys.module.service.AuthorizedMenuService;
import org.pkaq.eva.sys.user.service.UserService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 提供认证后的菜单和字典等初始化数据。
 * @author PKAQ
 */
@Slf4j
@Tag(name = "用户信息")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthCtrl extends Ctrl {
    // 字典查询与维护服务
    private final DictService dictService;

    // 当前用户可见菜单查询服务
    private final AuthorizedMenuService authorizedMenuService;

    // 用户管理服务
    private final UserService userService;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 加载当前用户菜单与按钮权限。
     * 从有效授权生成菜单树，并附加客户端所需的权限开关。
     */
    @GetMapping("/fetchMenus")
    @Operation(summary = "获取当前登录用户的信息(菜单.权限.消息)")
    public Response<Object> fetchMenus() {
        try {
            Response<Object> response = success(this.authorizedMenuService.fetchCurrentMenus());
            return AuthBootstrapResponse.fromSuccess(response, evaConfig.getResourcePermission().isEnable(),
                    evaConfig.getDataPermission().isEnable());
        } catch (Exception e) {
            log.error("获取当前用户菜单失败", e);
            return failure(CommonCodes.SERVER_ERROR);
        }
    }

    /**
     * 同步当前用户的字典快照。
     * 比较客户端版本与当前内容摘要，未变化时返回无正文的条件响应。
     */
    @GetMapping("/fetchDicts")
    @Operation(summary = "获取字典信息")
    public ResponseEntity<Response<Object>> fetchDicts() {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("private, no-store");
        headers.setVary(java.util.List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.COOKIE));
        try {
            DictSnapshot snapshot = dictService.snapshot();
            headers.setETag(snapshot.etag());
            // 正常200由Spring在统一响应Advice之前处理条件GET，命中时输出无体304。
            return new ResponseEntity<>(success(snapshot.data()), headers, HttpStatus.OK);
        } catch (DictSourceException exception) {
            return new ResponseEntity<>(failure(SysCodes.DICT_SNAPSHOT_INVALID), headers, HttpStatus.CONFLICT);
        }
    }
}

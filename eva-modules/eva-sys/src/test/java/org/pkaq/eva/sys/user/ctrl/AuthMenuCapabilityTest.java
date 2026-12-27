package org.pkaq.eva.sys.user.ctrl;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.sys.dict.service.DictService;
import org.pkaq.eva.sys.module.service.AuthorizedMenuService;
import org.pkaq.eva.sys.module.vo.ModuleMenuVo;
import org.pkaq.eva.sys.user.service.UserService;
import org.pkaq.eva.web.advice.CommonResponseAdvice;
import org.pkaq.eva.web.mvc.vo.AuthBootstrapResponse;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 通过实际菜单控制器、CommonResponseAdvice和ResponseUtil验证兼容外层能力。
 *
 * @author PKAQ
 * @date 2026-10-28
 */
class AuthMenuCapabilityTest {
    @Test
    void keepsArrayAndCurrentEnable() throws Exception {
        EvaConfig config = new EvaConfig();
        AuthorizedMenuService menus = mock(AuthorizedMenuService.class);
        AuthCtrl controller = new AuthCtrl(mock(DictService.class), menus, mock(UserService.class), config);
        ModuleMenuVo menu = new ModuleMenuVo();
        menu.setId(1L);
        menu.setRouteUrl("/sys/organization");
        menu.setResources(List.of("update"));
        when(menus.fetchCurrentMenus()).thenReturn(List.of(menu));
        for (boolean enabled : new boolean[] {true, false}) {
            config.getResourcePermission().setEnable(enabled);
            config.getResourcePermission().setStrict(!enabled);
            Response<Object> body = controller.fetchMenus();
            assertInstanceOf(AuthBootstrapResponse.class, body);
            JsonNode json = serialize(body);
            assertTrue(json.path("resourcePermissionEnabled").isBoolean());
            assertEquals(enabled, json.path("resourcePermissionEnabled").booleanValue());
            assertTrue(json.path("data").isArray());
            assertEquals(1, json.path("data").size());
            assertEquals("/sys/organization", json.path("data").path(0).path("routeUrl").stringValue());
            JsonNode grant = json.path("data").path(0).path("resources").path(0);
            assertTrue(grant.isString());
            assertEquals("update", grant.stringValue());
            assertEquals("0x00100-00001", json.path("code").stringValue());
            assertEquals("合成响应消息", json.path("message").stringValue());
            assertFalse(json.path("data").path(0).has("resourcePermissionEnabled"));
        }
    }

    @Test
    void rejectsFailedBootstrap() throws Exception {
        EvaConfig config = new EvaConfig();
        AuthorizedMenuService menus = mock(AuthorizedMenuService.class);
        AuthCtrl controller = new AuthCtrl(mock(DictService.class), menus, mock(UserService.class), config);
        when(menus.fetchCurrentMenus()).thenReturn(List.of());
        JsonNode empty = serialize(controller.fetchMenus());
        assertTrue(empty.path("resourcePermissionEnabled").isBoolean());
        assertFalse(empty.path("resourcePermissionEnabled").booleanValue());
        assertTrue(empty.path("data").isArray());
        assertEquals(0, empty.path("data").size());
        when(menus.fetchCurrentMenus()).thenThrow(new SecurityException("合成初始化失败"));
        JsonNode failed = serialize(controller.fetchMenus());
        assertFalse(failed.path("success").booleanValue());
        assertFalse(failed.has("resourcePermissionEnabled"));
    }

    /**
     * 使用真实国际化解析和响应增强器输出菜单。
     * 为通用成功消息指定独立文案，校验响应包装后仍能按资源键解析。
     */
    private JsonNode serialize(Response<?> body) throws Exception {
        var messages = new StaticMessageSource();
        messages.addMessage(CommonCodes.OPERATE_SUCCESS.getKey(), LocaleContextHolder.getLocale(), "合成响应消息");
        var advice = new CommonResponseAdvice(new I18NHelper(messages));
        MockHttpServletResponse output = new MockHttpServletResponse();
        Object advised = advice.beforeBodyWrite(body,
                new MethodParameter(AuthCtrl.class.getMethod("fetchMenus"), -1), MediaType.APPLICATION_JSON,
                Object.class, new ServletServerHttpRequest(new MockHttpServletRequest()),
                new ServletServerHttpResponse(output));
        assertSame(body, advised);
        ResponseUtil.write(output, (Response<?>) advised);
        return JsonMapper.shared().readTree(output.getContentAsString());
    }
}

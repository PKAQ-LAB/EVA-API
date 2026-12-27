package org.pkaq.eva.web.mvc.ctrl;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.web.advice.CommonResponseAdvice;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证控制器与响应增强器对业务码、数据和消息的处理。
 */
class CommonResponseTest {
    // 直接使用控制器提供的受保护重载
    private final Ctrl controller = new Ctrl() { };

    /**
     * 验证通用操作的国际化消息。
     * 每种操作有独立响应码，切换语言后仍保留原始数据。
     */
    @Test
    void localizesActionsWithoutLosingData() {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n/core");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        var advice = new CommonResponseAdvice(new I18NHelper(source));
        var actions = List.of(CommonCodes.OPERATE_SUCCESS, CommonCodes.SAVE_SUCCESS, CommonCodes.EDIT_SUCCESS,
                CommonCodes.DELETE_SUCCESS, CommonCodes.QUERY_SUCCESS);
        var messages = List.of("Operation successful", "Saved successfully", "Edited successfully",
                "Deleted successfully", "Query successful");
        var previous = LocaleContextHolder.getLocaleContext();
        var data = List.of(123L);

        try {
            // 每种操作分别检查控制器保存的数据、最终状态码和中英文文案
            for (int i = 0; i < actions.size(); i++) {
                var action = actions.get(i);
                LocaleContextHolder.setLocale(Locale.CHINA);
                var response = controller.success(data, action);
                assertSame(action, response.getMtype());
                assertNull(response.getArgs());
                assertEquals("0x00100-0000" + (i + 1), action.getCode());
                assertSame(data, write(advice, response).getData());
                assertEquals(action.getCode(), response.getCode());
                assertTrue(response.isSuccess());
                assertEquals(action.getMsg(), response.getMessage());
                LocaleContextHolder.setLocale(Locale.US);
                assertEquals(messages.get(i), write(advice, controller.success(data, action)).getMessage());
            }
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
    }

    /**
     * 验证宿主自定义文案及带参数的错误。
     * 通用成功码不覆盖保存或显式消息，失败沿用原编码且参数只格式化一次。
     */
    @Test
    void protectsHostMessagesAndFailureCodes() {
        var source = new StaticMessageSource();
        var locale = LocaleContextHolder.getLocale();
        source.addMessage("0000", locale, "通用覆盖");
        source.addMessage("common.save_success", locale, "已存档");
        source.addMessage("0x00102-00001", locale, "未找到 {0}");
        var advice = new CommonResponseAdvice(new I18NHelper(source));
        var data = List.of(7);
        var saved = write(advice, controller.success(data, CommonCodes.SAVE_SUCCESS));
        assertEquals("0x00100-00002", saved.getCode());
        assertEquals("已存档", saved.getMessage());
        assertNull(write(advice, Response.failure(CommonCodes.NULL_MSG)).getMessage());
        var custom = write(advice, controller.success(data, "自定义成功"));
        assertEquals("自定义成功", custom.getMessage());
        assertSame(data, custom.getData());
        var missing = write(advice, Response.failure(CommonCodes.CAN_NOT_FIND_RECORD, data, "A{0}"));
        assertFalse(missing.isSuccess());
        assertEquals("0x00102-00001", missing.getCode());
        assertEquals("未找到 A{0}", missing.getMessage());
        assertSame(data, missing.getData());
        var unavailable = write(advice, Response.failure("会话服务暂时不可用"));
        assertFalse(unavailable.isSuccess());
        assertEquals(CommonCodes.OPERATE_FAILED.getCode(), unavailable.getCode());
        assertEquals("会话服务暂时不可用", unavailable.getMessage());
        var denied = write(advice, Response.failure(CommonCodes.PERMISSION_DENY));
        assertFalse(denied.isSuccess());
        assertEquals("0x00106-00001", denied.getCode());
        assertEquals(CommonCodes.PERMISSION_DENY.getMsg(), denied.getMessage());
    }

    /**
     * 调用实际响应增强器。
     * 使用模拟的 Servlet 响应接收请求无关的公共响应头。
     */
    private Response<?> write(CommonResponseAdvice advice, Response<?> body) {
        var servlet = new ServletServerHttpResponse(new MockHttpServletResponse());
        return (Response<?>) advice.beforeBodyWrite(body, null, MediaType.APPLICATION_JSON, null, null, servlet);
    }
}

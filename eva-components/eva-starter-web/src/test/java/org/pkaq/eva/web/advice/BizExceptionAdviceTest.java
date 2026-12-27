package org.pkaq.eva.web.advice;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.advice.ExceptionInfo;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizAssert;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 使用真实异常处理器验证业务错误响应与日志事件。
 *
 * @author EVA
 * @date 2026-12-26
 */
class BizExceptionAdviceTest {
    /**
     * 校验异常原因、日志摘要与国际化响应。
     * 使用同一条请求验证服务端出处及前端可见字段，避免泄露堆栈或二次格式化。
     */
    @Test
    void keepsCauseOutOfResponse() throws Exception {
        var code = CommonCodes.CHILD_EXIST;
        var source = new StaticMessageSource();
        source.addMessage(code.getCode(), Locale.ENGLISH, "By code {0}");
        source.addMessage(code.getKey(), Locale.ENGLISH, "By key {0}");
        source.addMessage(code.getKey(), Locale.CHINESE, "节点 {0}");
        var events = new ArrayList<ExceptionInfo>();
        var helper = new I18NHelper(source);
        var mvc = MockMvcBuilders.standaloneSetup(new FailureEndpoint())
                .setControllerAdvice(new ExceptionAdvice(event -> events.add((ExceptionInfo) event)),
                        new CommonResponseAdvice(helper)).build();
        var mapper = new JsonMapper();
        var response = mvc.perform(get("/cause")).andReturn().getResponse();
        var json = response.getContentAsString(StandardCharsets.UTF_8);
        var body = mapper.readTree(json);
        assertEquals(200, response.getStatus());
        assertEquals(4, body.size());
        assertFalse(body.get("success").asBoolean());
        assertEquals("0x00106-00001", body.get("code").asString());
        assertEquals(CommonCodes.PERMISSION_DENY.getMsg(), body.get("message").asString());
        assertTrue(body.get("data").isNull());
        assertFalse(json.contains("internal-only"));
        assertFalse(json.contains("stackTrace"));
        assertEquals(1, events.size());
        var info = events.getFirst();
        assertEquals(BizAssert.class.getName(), info.getClassName());
        assertEquals("newException", info.getMethod());
        assertEquals(BizException.class.getName(), info.getExceptionType());
        assertEquals(CommonCodes.PERMISSION_DENY.getMsg(), info.getSummary());

        // 两种语言都按枚举键解析，英文同时存在数字键时仍保留业务域的语义。
        for (var locale : new Locale[]{Locale.ENGLISH, Locale.CHINESE}) {
            var result = mvc.perform(get("/args").locale(locale)).andReturn().getResponse();
            var failure = mapper.readTree(result.getContentAsByteArray());
            assertEquals(200, result.getStatus());
            assertEquals(code.getCode(), failure.get("code").asString());
            String expected = Locale.ENGLISH.equals(locale) ? "By key A{0}" : "节点 A{0}";
            assertEquals(expected, failure.get("message").asString());
            assertTrue(failure.get("data").isNull());
            assertEquals("[A{0}] 下还有其他记录，无法删除", events.getLast().getSummary());
        }
        var data = mvc.perform(get("/data")).andReturn().getResponse();
        assertEquals(30, mapper.readTree(data.getContentAsByteArray()).get("data").get("retrySeconds").asInt());
    }

    /**
     * 提供只用于验证异常路径的模拟请求入口。
     */
    @RestController
    static class FailureEndpoint {
        /**
         * 模拟仅携带异常原因的失败。
         * 触发单原因重载，验证原因不进入响应。
         */
        @GetMapping("/cause")
        public void failWithCause() {
            CommonCodes.PERMISSION_DENY.newException(new IllegalStateException("internal-only"));
        }

        /**
         * 模拟业务文案带格式化参数的失败。
         * 参数保留占位符字面量，以便识别二次格式化。
         */
        @GetMapping("/args")
        public void failWithArguments() {
            CommonCodes.CHILD_EXIST.newException(new IllegalStateException("internal-only"), "A{0}");
        }

        /**
         * 模拟旧版业务数据构造器。
         * 客户端仍能从失败响应读取重试时间。
         */
        @GetMapping("/data")
        public void failWithData() {
            throw new BizException(CommonCodes.PARAM_ERROR, Map.of("retrySeconds", 30));
        }
    }
}

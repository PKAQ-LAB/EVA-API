package org.pkaq.eva.sys.config;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.core.util.SpringUtils;
import org.pkaq.eva.core.util.json.JacksonObjectMapper;
import org.pkaq.eva.sys.dict.annotation.Dict;
import org.pkaq.eva.sys.dict.service.IDictService;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证字典注解在 Jackson 3 中按当前身份和字段类型选择翻译规则。
 */
class JacksonCodeSerializerTest {
    /**
     * 验证缓存的字段序列化器不会复用前一请求的身份或显示值。
     * 同一对象在登录期间输出文案，身份解绑后重新输出编码且不再查询字典。
     */
    @Test
    void translatesOnlyForBoundUser() {
        var mapper = new JacksonObjectMapper();
        var sample = new DictSample();
        var user = new CurrentUser().setUserId(7L).setTenantId(2L);
        var service = mock(IDictService.class);
        when(service.queryDict("STATUS")).thenReturn(Map.of("1", "启用"));

        try (var beans = mockStatic(SpringUtils.class)) {
            beans.when(() -> SpringUtils.getBean(IDictService.class)).thenReturn(service);
            UserContext.runWith(user, () -> {
                var tree = mapper.readTree(mapper.writeValueAsString(sample));
                assertEquals("启用", tree.get("status").stringValue());
                assertEquals("1", tree.get("original").stringValue());
                assertEquals(1, tree.get("count").intValue());
            });
            assertEquals("1", mapper.readTree(mapper.writeValueAsString(sample)).get("status").stringValue());
            verify(service).queryDict("STATUS");
            verifyNoMoreInteractions(service);
        }
    }

    /**
     * 验证字典来源受限时保留原码。
     * 同一身份依次遇到无匹配项和拒绝访问时，均不得替换为其他来源的文案。
     */
    @Test
    void keepsCodeWhenMissingOrDenied() {
        var mapper = JsonMapper.shared();
        var sample = new DictSample();
        var user = new CurrentUser().setUserId(7L).setTenantId(2L);
        var service = mock(IDictService.class);
        when(service.queryDict("STATUS")).thenReturn(Map.of()).thenThrow(new SecurityException("无权访问"));

        try (var beans = mockStatic(SpringUtils.class)) {
            beans.when(() -> SpringUtils.getBean(IDictService.class)).thenReturn(service);
            UserContext.runWith(user, () -> {
                assertEquals("1", mapper.readTree(mapper.writeValueAsString(sample)).get("status").stringValue());
                assertEquals("1", mapper.readTree(mapper.writeValueAsString(sample)).get("status").stringValue());
            });
            verify(service, times(2)).queryDict("STATUS");
            verifyNoMoreInteractions(service);
        }
    }

    /**
     * 将可翻译字段、未指定字典的字段和非字符串字段放在同一对象中核对输出。
     */
    private static final class DictSample {
        // 需要翻译的状态编码
        @Dict("STATUS")
        public String status = "1";

        // 缺省字典时保留的状态编码
        @Dict
        public String original = "1";

        // 数量必须保持数值类型
        @Dict("STATUS")
        public int count = 1;
    }
}

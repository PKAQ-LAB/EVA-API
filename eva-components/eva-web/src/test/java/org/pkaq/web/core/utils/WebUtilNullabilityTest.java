package org.pkaq.web.core.utils;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对集合和请求工具的可空类型声明及实际行为。
 */
class WebUtilNullabilityTest {
    /**
     * 校验空引用和类型注解。
     * 集合与映射保持空值安全，反射可从参数和返回类型读取 JSpecify 声明。
     */
    @Test
    void retainsNullableTypes() throws ReflectiveOperationException {
        assertThat(CollectionUtils.isEmpty((Collection<?>) null)).isTrue();
        assertThat(CollectionUtils.isEmpty((Map<?, ?>) null)).isTrue();
        assertThat(!CollectionUtils.isEmpty((Collection<?>) null)).isFalse();
        var argument = CollectionUtils.class.getMethod("isEmpty", Collection.class).getAnnotatedParameterTypes()[0];
        var result = WebUtil.class.getMethod("getCookieVal", String.class).getAnnotatedReturnType();
        assertThat(argument.isAnnotationPresent(Nullable.class)).isTrue();
        assertThat(result.isAnnotationPresent(Nullable.class)).isTrue();
    }

    /**
     * 验证缺失的 Cookie 和清除逻辑。
     * 缺失时返回空引用，移除时继续写入有效期为零的 Cookie。
     */
    @Test
    void acceptsMissingCookie() {
        var response = new MockHttpServletResponse();
        assertThat(WebUtil.getCookieVal(new MockHttpServletRequest(), "session")).isNull();
        WebUtil.removeCookie(response, "session");
        assertThat(response.getCookie("session").getMaxAge()).isZero();
    }
}

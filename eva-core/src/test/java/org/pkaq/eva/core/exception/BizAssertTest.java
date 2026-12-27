package org.pkaq.eva.core.exception;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.util.Snowflake;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证业务断言在有无异常原因、消息参数及响应数据时的兼容行为。
 *
 * @author EVA
 * @date 2026-12-26
 */
class BizAssertTest {
    /**
     * 验证编号生成失败时的提示与日志。
     * 将起始时间设在未来以触发时钟检查，技术原因只保留在异常链中。
     */
    @Test
    void keepsClockDetailsInCause() {
        var generator = new Snowflake(1, Long.MAX_VALUE);
        var failure = assertThrows(BizException.class, generator::nextId);
        assertEquals("0x00101-00007", failure.getBizCode().getCode());
        assertEquals("操作暂时无法完成，请稍后重试", failure.getMessage());
        assertNull(failure.getData());
        assertTrue(failure.getCause().getMessage().contains("时间回拨"));
    }

    /**
     * 验证原因只保留在服务端。
     * 兼容旧版编译后调用的数据构造器及带参数的必填检查。
     */
    @Test
    void separatesCauseFromPayload() {
        var code = CommonCodes.CHILD_EXIST;
        var cause = new IllegalStateException("内部原因");
        var error = assertThrows(BizException.class, () -> code.newException(cause));
        assertSame(cause, error.getCause());
        assertNull(error.getData());
        assertEquals(code.getMsg(), error.getMessage());
        var legacy = new BizException(code, (Object) cause);
        assertSame(cause, legacy.getCause());
        assertNull(legacy.getData());
        var missing = assertThrows(BizException.class, () -> code.assertNotNullException(null, cause, "研发部"));
        assertSame(cause, missing.getCause());
        assertEquals("[研发部] 下还有其他记录，无法删除", missing.getMessage());
    }

    /**
     * 验证单参数格式化与业务数据的不同用途。
     * 保留旧构造器的数据语义，防止异常参数和数组改写影响消息。
     */
    @Test
    void keepsArgumentsIsolated() {
        var code = CommonCodes.CHILD_EXIST;
        var args = new Object[]{"研发部"};
        var error = BizException.withArgs(code, args);
        args[0] = "外部修改";
        error.getArgs()[0] = "回写";
        assertEquals("研发部", error.getArgs()[0]);
        assertEquals("[研发部] 下还有其他记录，无法删除", error.getMessage());
        assertNull(error.getData());
        assertEquals("旧数据", new BizException(code, "旧数据").getData());
        assertEquals("新数据", BizException.withData(code, "新数据").getData());
        var internal = new IllegalArgumentException("内部详情");
        assertNull(BizException.withArgs(code, internal).getArgs()[0]);
        assertNull(BizException.withData(code, internal).getData());
        assertEquals(0, assertThrows(BizException.class, () -> code.newException()).getArgs().length);
    }

    /**
     * 区分必填内容和必填引用。
     * 验证空白、容器和数组的边界，同时保持原空集合失败参数。
     */
    @Test
    void rejectsBlankAndEmptyValues() {
        var code = CommonCodes.PARAM_ERROR;
        Object[] missing = {null, "", "  \t", "　", List.of(), Map.of(), new int[0], new String[0], Optional.empty()};

        // 每种空值都应立即中止业务处理并保留当前业务码。
        for (Object value : missing) {
            assertSame(code, assertThrows(BizException.class, () -> code.assertNotBlank(value)).getBizCode());
        }
        assertEquals(List.of(), assertThrows(BizException.class, () -> code.assertNotBlank(List.of())).getArgs()[0]);
        code.assertNotBlank(" 研发部 ");
        code.assertNotBlank(List.of("数据"));
        code.assertNotBlank(new int[]{0});
        code.assertNotBlank(Map.of("数量", 0));
        code.assertNotNull("");
        assertThrows(BizException.class, () -> code.assertNotNull(null));
    }
}

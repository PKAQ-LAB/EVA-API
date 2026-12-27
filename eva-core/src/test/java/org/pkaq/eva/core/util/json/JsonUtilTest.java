package org.pkaq.eva.core.util.json;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 核验 JSON 工具迁移后业务快照、登录参数和签名正文的读写契约。
 */
class JsonUtilTest {
    /**
     * 验证解析异常策略与目标类型解耦。
     * 普通类型与泛型分别覆盖严格、可空及兼容入口。
     */
    @Test
    void reportsInvalidJsonConsistently() {
        var type = new TypeReference<List<Long>>() { };
        assertEquals(List.of(1L), JsonUtil.parseStrict("[1]", type));
        assertEquals(1L, JsonUtil.parseOrNull("1", Long.class));
        assertNull(JsonUtil.parseOrNull("[", type));
        assertNull(JsonUtil.parseOrNull("[", Long.class));
        assertThrows(RuntimeException.class, () -> JsonUtil.parseStrict("[", type));
        assertThrows(RuntimeException.class, () -> JsonUtil.parseStrict("[", Long.class));
        assertNull(JsonUtil.parse("[", Long.class));
        assertThrows(RuntimeException.class, () -> JsonUtil.parse("[", type));
    }

    /**
     * 验证新旧快照的时间精度和账号标识。
     * 读取旧 ISO 文本保留小数秒，重新输出时统一到秒并保留长整数精度。
     */
    @Test
    void readsLegacySnapshotsAndWritesSeconds() {
        String legacy = """
                [{"id":"9007199254740993","time":"2026-12-15T08:15:00.123","extra":true}]
                """;
        Snapshot snapshot = JsonUtil.parse(legacy, new TypeReference<List<Snapshot>>() { }).getFirst();
        assertEquals(123000000, snapshot.time().getNano());
        byte[] bytes = JsonUtil.toJsonAsBytes(snapshot);
        var tree = JsonUtil.readTree(bytes);
        assertEquals("9007199254740993", tree.get("id").stringValue());
        assertEquals("2026-12-15 08:15:00", tree.get("time").stringValue());
        assertEquals(new Snapshot(9007199254740993L, snapshot.time().withNano(0)),
                JsonUtil.parse(new ByteArrayInputStream(bytes), Snapshot.class));
    }

    /**
     * 验证显式指定的字段格式优先。
     * 自定义字段按自身格式往返，空值和无效日期不产生替代时间。
     */
    @Test
    void honorsExplicitFormatAndRejectsInvalidDates() {
        var sample = new Appointment(LocalDateTime.of(2026, 12, 15, 8, 15));
        String json = JsonUtil.toJson(sample);
        assertEquals("{\"start\":\"2026/12/15 08:15\"}", json);
        assertEquals(sample, JsonUtil.parse(json, Appointment.class));
        assertNull(JsonUtil.parse("null", LocalDateTime.class));
        assertNull(JsonUtil.parse("\"2026-02-30 08:15:00\"", LocalDateTime.class));
    }

    /**
     * 核对签名使用的紧凑正文。
     * 保持输入顺序、数值和中文字符，非 JSON 文本只移除换行。
     */
    @Test
    void keepsSignedBodyStable() {
        assertEquals("{\"z\":1.0,\"a\":\"中文😀\",\"l\":9007199254740993,\"x\":null}",
                JsonUtil.normalizeJsonBody("{ 'z':1.00,'a':\"中文😀\",'l':9007199254740993,'x':null}"));
        assertEquals("abc", JsonUtil.normalizeJsonBody("a\r\nb\nc"));
    }

    /**
     * 模拟跨版本读取的业务快照。
     */
    private record Snapshot(
            // 账号标识
            long id,
            // 快照时间
            LocalDateTime time) { }

    /**
     * 模拟使用独立时间格式的业务数据。
     */
    private record Appointment(
            // 预约开始时间
            @JsonFormat(pattern = "yyyy/MM/dd HH:mm") LocalDateTime start) { }
}

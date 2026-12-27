package org.pkaq.eva.sys.dict.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.sys.dict.cache.DictCacheHelper.Owner;

/**
 * 同一次数据库读取形成的不可变字典快照与身份绑定校验值。
 * @author PKAQ
 * @date 2026-11-01
 */
public record DictSnapshot(
        // 字典快照的条件请求标识
        String etag,
        // 按字典类型和明细编码索引的显示值
        Map<String, Map<String, String>> data) {
    /**
     * 从可信身份、实际来源和有序投影生成校验值，不依赖共享缓存。
     * 摘要计算覆盖快照内容，使客户端能够识别未变化的数据。
     */
    static DictSnapshot create(CurrentUser user, List<Owner> owners,
                               Map<String, LinkedHashMap<String, String>> values) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前JVM不支持SHA-256", exception);
        }
        append(digest, "dict-snapshot-v1");
        append(digest, String.valueOf(user.getTenantId()));
        append(digest, String.valueOf(user.getUserId()));
        append(digest, String.valueOf(owners.size()));
        owners.forEach(owner -> {
            append(digest, owner.schema());
            append(digest, owner.category());
        });
        append(digest, String.valueOf(values.size()));
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        values.forEach((code, items) -> {
            // 快照中的字典必须具备编码和明细映射
            if (code == null || code.isBlank() || items == null) {
                throw new DictSourceException();
            }
            append(digest, code);
            append(digest, String.valueOf(items.size()));
            Map<String, String> labels = new LinkedHashMap<>();
            items.forEach((key, label) -> {
                // 字典项缺少编码或显示值时禁止生成快照
                if (key == null || key.isBlank() || label == null) {
                    throw new DictSourceException();
                }
                append(digest, key);
                append(digest, label);
                labels.put(key, label);
            });
            copy.put(code, Collections.unmodifiableMap(labels));
        });
        return new DictSnapshot("W/\"dict-v1-" + HexFormat.of().formatHex(digest.digest()) + "\"",
                Collections.unmodifiableMap(copy));
    }

    /**
     * 向摘要写入一个字段。
     * 先记录字节长度再添加正文，避免不同字段组合产生相同输入。
     */
    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}

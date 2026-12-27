package org.pkaq.eva.sys.module;

/**
 * 无命名空间的前端操作标识，不参与HTTP权限匹配。
 * @author PKAQ
 * @date 2026-11-01
 */
public final class ModuleActionKey {
    /**
     * 限制资源键工具实例化。
     * 资源定义和授权输出共用规范化规则。
     */
    private ModuleActionKey() {
    }

    /**
     * 空值归一为NULL，自定义标识使用最长64字符的lowerCamel形式。
     * 去除首尾空白并检查首字符、长度和允许的字符集。
     */
    public static String normalize(String value) {
        // 未设置操作键的资源保留空值
        if (value == null || value.isBlank()) {
            return null;
        }
        String key = value.trim();

        // 操作键必须以小写字母开头且仅含允许字符
        if (!key.matches("[a-z][A-Za-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("操作key格式不合法");
        }
        return key;
    }
}

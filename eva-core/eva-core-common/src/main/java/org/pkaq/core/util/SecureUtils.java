package org.pkaq.core.util;

import org.springframework.util.DigestUtils;

/**
 * 计算业务协议使用的 MD5 摘要。
 */
public class SecureUtils {
    /**
     * 计算文本的 MD5 摘要。
     * 用十六进制字符串表示 MD5 结果。
     */
    public static String md5(String data) {
        return DigestUtils.md5DigestAsHex(data.getBytes());
    }
}

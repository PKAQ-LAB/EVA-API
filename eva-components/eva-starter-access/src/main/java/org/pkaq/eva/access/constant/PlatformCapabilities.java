package org.pkaq.eva.access.constant;

/**
 * 平台级能力编码。
 *
 * @author PKAQ
 */
public final class PlatformCapabilities {
    public static final String TENANT_INSPECT = "PLATFORM_TENANT_INSPECT";

    /**
     * 初始化平台能力集合。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private PlatformCapabilities() {
    }
}

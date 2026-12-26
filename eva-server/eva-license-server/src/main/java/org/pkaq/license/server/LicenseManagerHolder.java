package org.pkaq.license.server;

import de.schlichtherle.license.LicenseManager;
import de.schlichtherle.license.LicenseParam;

/**
 * 证书管理器
 */
public class LicenseManagerHolder {

    private static volatile LicenseManager licenseManager = null;

    /**
     * 初始化许可证管理器持有器。
     * 限制外部实例化，调用方通过静态入口使用这些能力。
     */
    private LicenseManagerHolder() {
    }

    /**
     * 读取许可证管理器。
     * 取得负责许可证安装和校验的管理实例。
     */
    public static LicenseManager getLicenseManager(LicenseParam param) {
        // 首次使用许可证管理器时才进入同步初始化
        if (licenseManager == null) {
            synchronized (LicenseManagerHolder.class) {
                // 取得锁后再次检查，避免并发创建重复实例
                if (licenseManager == null) {
                    licenseManager = new LicenseManager(param);
                }
            }
        }
        return licenseManager;
    }
}
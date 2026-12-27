package org.pkaq.eva.license;

import de.schlichtherle.license.CipherParam;
import de.schlichtherle.license.DefaultCipherParam;
import de.schlichtherle.license.DefaultKeyStoreParam;
import de.schlichtherle.license.DefaultLicenseParam;
import de.schlichtherle.license.KeyStoreParam;
import de.schlichtherle.license.LicenseManager;
import de.schlichtherle.license.LicenseParam;
import java.util.prefs.Preferences;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

/**
 * 证书管理器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class LicenseManagerHolder {

    // 证书路径与公钥库配置
    private final LicenseProperties properties;

    /**
     * 读取许可证管理器。
     * 取得负责许可证安装和校验的管理实例。
     */
    @Bean
    public LicenseManager getLicenseManager() {
        return new LicenseManager(this.initLicenseParams());
    }

    /**
     * 初始化证书的相关参数
     * 根据证书存储位置和密钥配置准备许可参数。
     */
    private LicenseParam initLicenseParams() {
        Class<LicenseVerify> clazz = LicenseVerify.class;

        // 沿用迁包前的许可证存储节点，避免已安装的证书因类名变化而失效。
        Preferences pre = Preferences.userRoot().node("/org/pkaq/core/license");
        CipherParam cipherParam = new DefaultCipherParam(properties.getKeystorePwd());
        String path = properties.getPath();

        // 相对资源路径仍按旧版的包目录查找，绝对路径直接使用。
        if (null != path && !path.startsWith("/")) {
            path = "/org/pkaq/core/license/" + path;
        }
        KeyStoreParam pubStoreParam = new DefaultKeyStoreParam(clazz,
                path,
                properties.getAlias(),
                properties.getKeystorePwd(), null);
        return new DefaultLicenseParam(properties.getSubject(), pre, pubStoreParam, cipherParam);
    }

}

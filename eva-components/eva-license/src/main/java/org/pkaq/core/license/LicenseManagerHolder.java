package org.pkaq.core.license;

import de.schlichtherle.license.*;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.properties.EvaConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.prefs.Preferences;

/**
 * 证书管理器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class LicenseManagerHolder {

    // EVA 应用配置
    private final EvaConfig evaConfig;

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
        Preferences pre = Preferences.userNodeForPackage(clazz);
        CipherParam cipherParam = new DefaultCipherParam(evaConfig.getLicense().getKeystorePwd());
        KeyStoreParam pubStoreParam = new DefaultKeyStoreParam(clazz,
                evaConfig.getLicense().getPath(),
                evaConfig.getLicense().getAlias(),
                evaConfig.getLicense().getKeystorePwd(), null);
        return new DefaultLicenseParam(evaConfig.getLicense().getSubject(), pre, pubStoreParam, cipherParam);
    }

}
package org.pkaq.license.server;

import de.schlichtherle.license.*;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.util.NetUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.InetAddress;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;

/**
 * 安装并校验许可证，核对本机设备是否在授权范围内。
 */
@Slf4j
@Component
public class LicenseVerify {

    // 许可证签发与验证配置
    @Autowired
    private LicenseConfig licenseConfig;

    /**
     * 安装证书证书
     * 交由许可证管理器载入授权文件并处理安装结果。
     */
    public void install() {
        try {
            LicenseManager licenseManager = getLicenseManager();
            licenseManager.install(new File(licenseConfig.getLicPath()));
            log.info("安装证书成功!");
        } catch (Exception e) {
            log.error("授权已过期, 安装证书失败!", e);
            Runtime.getRuntime().halt(1);
        }

    }

    /**
     * 读取许可证管理器。
     * 取得负责许可证安装和校验的管理实例。
     */
    private LicenseManager getLicenseManager() {
        return LicenseManagerHolder.getLicenseManager(initLicenseParams());
    }

    /**
     * 初始化证书的相关参数
     * 根据证书存储位置和密钥配置准备许可参数。
     */
    private LicenseParam initLicenseParams() {
        Class<LicenseVerify> clazz = LicenseVerify.class;

        // 沿用迁包前的许可证存储节点，避免已安装的证书因类名变化而失效。
        Preferences pre = Preferences.userRoot().node("/org/pkaq/core/license");
        CipherParam cipherParam = new DefaultCipherParam(licenseConfig.getPub().getKeystorePwd());
        KeyStoreParam pubStoreParam = new DefaultKeyStoreParam(clazz,
                LicenseConfig.storePath(licenseConfig.getPub().getPath()),
                licenseConfig.getPub().getAlias(),
                licenseConfig.getPub().getKeystorePwd(), null);
        return new DefaultLicenseParam(licenseConfig.getSubject(), pre, pubStoreParam, cipherParam);
    }

    /**
     * 验证证书的合法性
     * 依据本机信息检查已安装许可证的有效性。
     */
    public boolean vertify() {
        try {
            LicenseManager licenseManager = getLicenseManager();
            LicenseContent verify = licenseManager.verify();
            log.info("验证证书成功!");
            Map<String, String> extra = (Map) verify.getExtra();
            String ip = extra.get("ip");
            InetAddress inetAddress = InetAddress.getLocalHost();
            String localIp = inetAddress.toString().split("/")[1];

            // 校验主机地址是否与授权信息相符
            if (!Objects.equals(ip, localIp)) {
                log.error("IP 地址验证不通过");
                return false;
            }
            String mac = extra.get("mac");
            String localMac = getLocalMac(inetAddress);

            // 校验本机硬件地址是否满足许可约束
            if (!Objects.equals(mac, localMac)) {
                log.error("MAC 地址验证不通过");
                return false;
            }
            log.info("IP、MAC地址验证通过");
            return true;
        } catch (LicenseContentException ex) {
            log.error("证书已经过期!", ex);
            return false;
        } catch (Exception e) {
            log.error("验证证书失败!", e);
            return false;
        }
    }

    /**
     * 得到本机 mac 地址
     * 读取当前设备的网络接口标识用于许可核验。
     *
     * @param inetAddress
     */
    private String getLocalMac(InetAddress inetAddress) {
        return NetUtils.getMacAddress(inetAddress).toUpperCase();
    }
}
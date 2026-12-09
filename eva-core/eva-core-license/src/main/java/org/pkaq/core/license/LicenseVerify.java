package org.pkaq.core.license;

import de.schlichtherle.license.LicenseContent;
import de.schlichtherle.license.LicenseContentException;
import de.schlichtherle.license.LicenseManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.util.NetUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.InetAddress;
import java.util.Map;
import java.util.Objects;

/**
 * 校验授权文件中的许可范围和部署环境约束。
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class LicenseVerify {

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 许可证管理器
    private final LicenseManager licenseManager;

    /**
     * 初始化安装证书证书
     * 按本地授权配置创建许可校验所需的参数。
     */
    public void init() {
        try {
            log.info(new File(evaConfig.getLicense().getLicense()).getAbsolutePath());
            ClassPathResource classPathResource = new ClassPathResource(evaConfig.getLicense().getLicense());

            licenseManager.install(classPathResource.getFile());
            log.info("安装证书成功!");
        } catch (Exception e) {
            log.error("授权已过期, 安装证书失败!", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /**
     * 安装证书证书
     * 交由许可证管理器载入授权文件并处理安装结果。
     */
    public void install() {
        try {
            licenseManager.install(new File(evaConfig.getLicense().getLicense()));
            log.info("安装证书成功!");
        } catch (Exception e) {
            log.error("授权已过期, 安装证书失败!", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /**
     * 验证证书的合法性
     * 依据本机信息检查已安装许可证的有效性。
     */
    public boolean vertify() {
        try {
            LicenseContent verify = licenseManager.verify();
            log.info("验证证书成功!");
            Map<String, String> extra = (Map) verify.getExtra();
            String ip = extra.get("ip");
            InetAddress inetAddress = InetAddress.getLocalHost();
            String localIp = inetAddress.toString().split("/")[1];

            // 核对授权范围绑定的主机地址
            if (!Objects.equals(ip, localIp)) {
                log.error("IP 地址验证不通过");
                return false;
            }
            String mac = extra.get("mac");
            String localMac = getLocalMac(inetAddress);

            // 核对许可证绑定的硬件地址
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
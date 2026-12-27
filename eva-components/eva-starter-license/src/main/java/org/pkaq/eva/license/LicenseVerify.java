package org.pkaq.eva.license;

import de.schlichtherle.license.LicenseContent;
import de.schlichtherle.license.LicenseContentException;
import de.schlichtherle.license.LicenseManager;
import jakarta.annotation.PostConstruct;
import java.io.File;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.core.util.NetUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 校验授权文件中的许可范围和部署环境约束。
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class LicenseVerify {

    // 证书路径与公钥库配置
    private final LicenseProperties properties;

    // 许可证管理器
    private final LicenseManager licenseManager;

    /**
     * 按配置安装许可证。
     * 未配置来源时沿用已安装证书，配置文件路径时优先使用外部文件。
     */
    @PostConstruct
    public void init() {
        String source = properties.getLicense();

        // 已由部署流程预装证书时只保留请求校验。
        if (!StringUtils.hasText(source)) {
            return;
        }

        // 兼容旧配置中的相对类路径及外部文件路径。
        if (!source.startsWith("classpath:") && new File(source).isFile()) {
            install();
            return;
        }
        ClassPathResource resource = new ClassPathResource(source.replaceFirst("^classpath:", ""));
        try (var input = resource.getInputStream()) {
            var copy = Files.createTempFile("eva-license-", ".lic");
            try {
                Files.copy(input, copy, StandardCopyOption.REPLACE_EXISTING);
                licenseManager.install(copy.toFile());
            } finally {
                Files.deleteIfExists(copy);
            }
        } catch (Exception exception) {
            throw new IllegalStateException("无法安装类路径许可证", exception);
        }
    }

    /**
     * 从外部文件安装许可证。
     * 安装失败时将原因交给宿主处理，允许正常执行关闭流程。
     */
    public void install() {
        try {
            licenseManager.install(new File(properties.getLicense()));
        } catch (Exception exception) {
            throw new IllegalStateException("无法安装外部许可证", exception);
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

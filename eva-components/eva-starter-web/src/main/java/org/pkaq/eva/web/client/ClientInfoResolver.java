package org.pkaq.eva.web.client;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.web.constant.WebConstants;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 客户端IP和User-Agent信息解析器。
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
public class ClientInfoResolver {

    private static final String UNKNOWN = "UNKNOWN";
    private static final Pattern ANDROID_MODEL = Pattern.compile("Android[^;]*;\\s*([^;)]+?)(?:\\s+Build/|;|\\))",
            Pattern.CASE_INSENSITIVE);

    // EVA 应用配置
    private final EvaWebProperties webProperties;

    /**
     * 解析客户端信息。
     * 从网络地址和客户端标识提取设备、系统、浏览器及版本。
     *
     * @param request HTTP请求
     * @return 客户端信息
     */
    public ClientInfo resolve(HttpServletRequest request) {
        String userAgent = valueOrUnknown(request.getHeader("User-Agent"));
        String deviceType = resolveDeviceType(userAgent, request.getHeader(WebConstants.DEVICE));
        String deviceModel = resolveDeviceModel(userAgent);
        NameVersion os = resolveOs(userAgent);
        NameVersion browser = resolveBrowser(userAgent);
        String clientVersion = valueOrUnknown(request.getHeader(WebConstants.VERSION));
        String fingerprintSource = String.join("|", deviceType, deviceModel, os.name(), browser.name());
        return new ClientInfo(resolveIp(request), userAgent, deviceType, deviceModel, os.name(), os.version(),
                browser.name(), browser.version(), clientVersion, sha256(fingerprintSource));
    }

    /**
     * 确定客户端来源地址。
     * 结合直接连接与可信代理配置解析转发链。
     */
    private String resolveIp(HttpServletRequest request) {
        String remoteAddress = normalizeIp(request.getRemoteAddr());

        // 直连来源不受信时忽略所有代理转发头
        if (!isTrustedProxy(remoteAddress)) {
            return remoteAddress;
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");

        // 转发链非空时从离服务最近的代理开始核验
        if (StringUtils.hasText(forwardedFor)) {
            String[] addresses = forwardedFor.split(",");

            // 从右向左剥离已知的可信代理地址
            for (int index = addresses.length - 1; index >= 0; index--) {
                String candidate = normalizeIp(addresses[index]);

                // 将遇到的首个非可信地址作为客户端来源
                if (candidate != null && !isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
        }
        String realIp = normalizeIp(request.getHeader("X-Real-IP"));
        return realIp == null ? remoteAddress : realIp;
    }

    /**
     * 核验转发方身份。
     * 以配置的代理地址范围判断转发头能否采信。
     */
    private boolean isTrustedProxy(String address) {
        // 地址缺失时不能认定为可信代理
        if (address == null) {
            return false;
        }
        List<String> trustedProxies = webProperties.getClientInfo().getTrustedProxies();
        return trustedProxies != null && trustedProxies.stream()
                .filter(StringUtils::hasText)
                .anyMatch(range -> contains(range.trim(), address));
    }

    /**
     * 判断地址是否属于指定网段。
     * 按网络前缀比较客户端地址和允许范围。
     */
    private boolean contains(String range, String address) {
        try {
            // 未配置网段前缀时按单个地址精确匹配
            if (!range.contains("/")) {
                return InetAddress.getByName(range).equals(InetAddress.getByName(address));
            }
            String[] parts = range.split("/", 2);
            byte[] network = InetAddress.getByName(parts[0]).getAddress();
            byte[] candidate = InetAddress.getByName(address).getAddress();
            int prefixLength = Integer.parseInt(parts[1]);

            // 拒绝地址族不同或掩码超出范围的网段
            if (network.length != candidate.length || prefixLength < 0 || prefixLength > network.length * 8) {
                return false;
            }

            // 逐位核对网络前缀是否一致
            for (int bit = 0; bit < prefixLength; bit++) {
                int mask = 1 << (7 - bit % 8);

                // 任一网络位不同即判定不在该网段
                if ((network[bit / 8] & mask) != (candidate[bit / 8] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException | NumberFormatException exception) {
            return false;
        }
    }

    /**
     * 规范化客户端地址。
     * 清理代理链中的地址表示，排除不可用值。
     */
    private String normalizeIp(String value) {
        // 空白地址不参与客户端来源解析
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String candidate = value.trim();
        try {
            // 带冒号的地址按 IPv6 格式校验
            if (candidate.contains(":")) {
                return candidate.matches("[0-9a-fA-F:]+")
                        ? InetAddress.getByName(candidate).getHostAddress() : null;
            }
            String[] segments = candidate.split("\\.", -1);

            // IPv4 地址必须包含四段数字
            if (segments.length != 4) {
                return null;
            }
            StringBuilder normalized = new StringBuilder();

            // 逐段校验并规范化 IPv4 地址
            for (String segment : segments) {
                // 每段地址仅允许一至三位数字
                if (!segment.matches("[0-9]{1,3}")) {
                    return null;
                }
                int octet = Integer.parseInt(segment);

                // 单段数值不可超过一个字节的取值范围
                if (octet > 255) {
                    return null;
                }

                // 从第二段起补入地址分隔点
                if (!normalized.isEmpty()) {
                    normalized.append('.');
                }
                normalized.append(octet);
            }
            return normalized.toString();
        } catch (UnknownHostException exception) {
            return null;
        }
    }

    /**
     * 判断终端类别。
     * 依据客户端特征区分桌面、移动等访问设备。
     */
    private String resolveDeviceType(String userAgent, String declaredDevice) {
        String lowerAgent = userAgent.toLowerCase(Locale.ROOT);

        // 优先识别自动抓取程序，避免计入终端设备
        if (lowerAgent.contains("bot") || lowerAgent.contains("spider") || lowerAgent.contains("crawler")) {
            return "BOT";
        }

        // 平板特征优先于通用移动端标记
        if (lowerAgent.contains("ipad") || lowerAgent.contains("tablet")) {
            return "TABLET";
        }

        // 将手机和移动浏览器识别为移动终端
        if (lowerAgent.contains("mobile") || lowerAgent.contains("iphone") || lowerAgent.contains("android")) {
            return "MOBILE";
        }

        // 其余可识别的客户端归入桌面端
        if (!UNKNOWN.equals(userAgent)) {
            return "DESKTOP";
        }
        return valueOrUnknown(declaredDevice).toUpperCase(Locale.ROOT);
    }

    /**
     * 提取设备型号。
     * 从客户端声明中识别可用型号，缺失时使用未知标记。
     */
    private String resolveDeviceModel(String userAgent) {
        Matcher matcher = ANDROID_MODEL.matcher(userAgent);

        // 从客户端标识中提取设备型号
        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        // 苹果平板使用产品系列作为设备型号
        if (userAgent.contains("iPad")) {
            return "iPad";
        }

        // 苹果手机使用产品系列作为设备型号
        if (userAgent.contains("iPhone")) {
            return "iPhone";
        }
        return UNKNOWN;
    }

    /**
     * 识别客户端操作系统。
     * 按系统特征匹配名称及版本。
     */
    private NameVersion resolveOs(String userAgent) {
        // 按客户端系统标记识别 Windows 版本
        if (userAgent.contains("Windows NT 10.0")) {
            return new NameVersion("Windows", "10+");
        }
        NameVersion android = match(userAgent, "Android", "Android[ /]([0-9.]+)");

        // 优先使用已解析的安卓系统版本
        if (!UNKNOWN.equals(android.name())) {
            return android;
        }
        NameVersion ios = match(userAgent, "iOS", "(?:CPU (?:iPhone )?OS|iPhone OS) ([0-9_]+)");

        // 将苹果移动系统版本规范为点分格式
        if (!UNKNOWN.equals(ios.name())) {
            return new NameVersion(ios.name(), ios.version().replace('_', '.'));
        }
        NameVersion macOs = match(userAgent, "macOS", "Mac OS X ([0-9_]+)");

        // 将苹果桌面系统版本规范为点分格式
        if (!UNKNOWN.equals(macOs.name())) {
            return new NameVersion(macOs.name(), macOs.version().replace('_', '.'));
        }

        // 排除移动系统后再识别通用 Linux 标识
        if (userAgent.contains("Linux")) {
            return new NameVersion("Linux", UNKNOWN);
        }
        return NameVersion.unknown();
    }

    /**
     * 识别浏览器。
     * 按浏览器标识提取产品及版本信息。
     */
    private NameVersion resolveBrowser(String userAgent) {
        NameVersion edge = match(userAgent, "Edge", "Edg(?:A|iOS)?/([0-9.]+)");

        // 优先匹配 Edge，避免被兼容标记误归为 Chrome
        if (!UNKNOWN.equals(edge.name())) {
            return edge;
        }
        NameVersion chrome = match(userAgent, "Chrome", "(?:Chrome|CriOS)/([0-9.]+)");

        // 已匹配 Chrome 时直接返回对应版本
        if (!UNKNOWN.equals(chrome.name())) {
            return chrome;
        }
        NameVersion firefox = match(userAgent, "Firefox", "(?:Firefox|FxiOS)/([0-9.]+)");

        // 使用 Firefox 标识提取浏览器版本
        if (!UNKNOWN.equals(firefox.name())) {
            return firefox;
        }

        // 同时存在浏览器和版本标记时才识别 Safari
        if (userAgent.contains("Safari/") && userAgent.contains("Version/")) {
            return match(userAgent, "Safari", "Version/([0-9.]+)");
        }
        return NameVersion.unknown();
    }

    /**
     * 提取客户端版本片段。
     * 使用指定规则从客户端描述中读取匹配结果。
     */
    private NameVersion match(String value, String name, String expression) {
        Matcher matcher = Pattern.compile(expression, Pattern.CASE_INSENSITIVE).matcher(value);
        return matcher.find() ? new NameVersion(name, matcher.group(1)) : NameVersion.unknown();
    }

    /**
     * 补齐缺失的终端资料。
     * 统一空白和未知值的展示形式。
     */
    private String valueOrUnknown(String value) {
        return !StringUtils.hasText(value) ? UNKNOWN : value.trim();
    }

    /**
     * 生成终端特征摘要。
     * 按固定算法计算输入摘要以便进行设备比对。
     */
    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前JVM不支持SHA-256", exception);
        }
    }

    /**
     * 保存从用户代理信息中解析出的系统或浏览器名称与版本。
     */
    private record NameVersion(
            // 识别出的操作系统或浏览器名称
            String name,
            // 识别出的操作系统或浏览器版本
            String version) {
        /**
         * 表示未识别的客户端。
         * 为名称和版本提供一致的缺省结果。
         */
        private static NameVersion unknown() {
            return new NameVersion(UNKNOWN, UNKNOWN);
        }
    }
}

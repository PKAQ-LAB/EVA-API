package org.pkaq.core.properties;

import lombok.Data;

import java.time.Duration;
import java.util.List;
import org.springframework.util.AntPathMatcher;

/**
 * 鉴权配置
 */
@Data
public class Auth {
    // 认证能力总开关，设备会话和OpenAPI仍保留各自的机制开关。
    private Authentication authentication = new Authentication();

    // 自助注册默认关闭，运行模式与认证机制由注册服务再次验证。
    private Registration registration = new Registration();

    // 公开静态资源路径
    private String[] webstatic;

    // 无需鉴权路径(无条件访问)
    private String[] anonymous;

    // 无需资源鉴权的路径
    private String[] permit;

    // 设备会话配置
    private Session session = new Session();

    // OpenAPI配置
    private OpenApi openApi;

    /**
     * 获取认证能力配置。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     *
     * @return 认证能力配置
     */
    public Authentication getAuthentication() {
        return null == authentication ? new Authentication() : authentication;
    }

    /**
     * 获取自助注册配置。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     *
     * @return 自助注册配置
     */
    public Registration getRegistration() {
        return null == registration ? new Registration() : registration;
    }

    /**
     * 判断是否启用身份认证能力。
     * 从认证配置读取总开关，供各访问通道使用。
     *
     * @return 是否启用认证
     */
    public boolean isAuthenticationEnabled() {
        return getAuthentication().isEnabled();
    }

    /**
     * 判断会话认证是否生效。
     * 同时检查身份认证总开关和会话认证开关。
     */
    public boolean isSessionEnabled() {
        return isAuthenticationEnabled() && getSession().isEnabled();
    }

    /**
     * 判断开放接口认证是否启用。
     * 同时检查身份认证总开关和开放接口认证开关。
     */
    public boolean isOpenApiEnabled() {
        return isAuthenticationEnabled() && getOpenApi().isEnabled();
    }

    /**
     * 读取签名允许的时间偏差。
     * 向签名校验方提供允许的请求时间偏差，单位为秒。
     */
    public long getSignatureTimestampToleranceSeconds() {
        return getOpenApi().getSignatureTimestampToleranceSeconds();
    }

    /**
     * 读取签名算法。
     * 读取用于生成和校验请求签名的算法配置。
     */
    public String getSignatureAlgorithm() {
        return getOpenApi().getSignatureAlgorithm();
    }

    /**
     * 匹配会话路径。
     * 检查请求地址是否属于会话认证的路径范围。
     */
    public boolean matchSessionPath(String path) {
        return isAuthenticationEnabled() && getSession().matchPath(path);
    }

    /**
     * 判断请求是否属于开放接口。
     * 检查请求地址是否需要开放接口凭据。
     */
    public boolean matchOpenApiPath(String path) {
        return isAuthenticationEnabled() && getOpenApi().matchPath(path);
    }

    /**
     * 读取会话认证配置。
     * 向认证链提供当前绑定的会话策略。
     */
    public Session getSession() {
        return session;
    }

    /**
     * 读取开放接口认证配置。
     * 优先使用绑定的配置，未提供时返回默认配置对象。
     */
    public OpenApi getOpenApi() {
        return null == openApi ? new OpenApi() : openApi;
    }

    /**
     * 匹配路径。
     * 对照该认证方式配置的路径规则检查请求地址。
     */
    private static boolean matchPath(String path, String[] patterns) {
        // 缺少请求路径时无法匹配
        if (path == null) {
            return false;
        }

        // 没有配置路径限制时接受全部路径
        if (patterns == null || patterns.length == 0) {
            return true;
        }

        AntPathMatcher matcher = new AntPathMatcher();

        // 依次匹配配置中的地址模式
        for (String pattern : patterns) {
            // 命中任一模式即可结束查找
            if (matcher.match(pattern, path)) {
                return true;
            }
        }

        return false;
    }

    /**
     * 认证能力总开关配置。
     *
     * @author PKAQ
     * @date 2026-10-07
     */
    @Data
    public static class Authentication {
        // 是否启用身份认证
        private boolean enabled = true;

        // 纯认证应用可单独读取角色，不启用资源授权、数据范围或档案查询
        private boolean loadRoles;
    }

    /**
     * 自助注册配置，不分配管理资料和权限。
     *
     * @author PKAQ
     * @date 2026-10-08
     */
    @Data
    public static class Registration {
        // 是否允许用户自助注册
        private boolean enabled;
    }

    /**
     * 配置设备会话的认证范围、凭据轮换周期、空闲超时和绝对有效期。
     */
    @Data
    public static class Session {
        // 活跃会话凭据轮换间隔
        private Duration rotationInterval = Duration.ofMinutes(10);

        // 会话闲置超时时长
        private Duration idleTimeout = Duration.ofDays(7);

        // 首次登录起算的会话最长有效期
        private Duration absoluteTimeout = Duration.ofDays(30);

        // 允许携带身份凭据访问的来源
        private List<String> trustedOrigins = List.of();
        // 是否启用设备会话认证
        private Boolean enabled;

        // 基于设备会话的认证路径(默认全量)
        private String[] paths;

        /**
         * 判断是否启用。
         * 以 enabled 的当前值作为判断依据。
         */
        public boolean isEnabled() {
            return null == enabled || enabled;
        }

        /**
         * 匹配路径。
         * 对照该认证方式配置的路径规则检查请求地址。
         */
        public boolean matchPath(String path) {
            // 会话认证关闭时不接管请求
            if (!isEnabled()) {
                return false;
            }

            return Auth.matchPath(path, paths);
        }
    }

    /**
     * 配置开放接口的认证范围、请求头约定和签名验证规则。
     */
    @Data
    public static class OpenApi {
        // 是否启用OpenAPI认证
        private Boolean enabled;

        // OpenAPI认证路径(默认全量)
        private String[] paths;

        // OpenAPI Header配置
        private Headers headers;

        // OpenAPI签名配置
        private Signature signature;

        /**
         * 判断是否启用。
         * 以 enabled 的当前值作为判断依据。
         */
        public boolean isEnabled() {
            return null == enabled || enabled;
        }

        /**
         * 读取请求头。
         * 优先使用绑定的配置，未提供时返回默认配置对象。
         */
        public Headers getHeaders() {
            return null == headers ? new Headers() : headers;
        }

        /**
         * 读取签名。
         * 优先使用绑定的配置，未提供时返回默认配置对象。
         */
        public Signature getSignature() {
            return null == signature ? new Signature() : signature;
        }

        /**
         * 读取签名允许的时间偏差。
         * 向签名校验方提供允许的请求时间偏差，单位为秒。
         */
        public long getSignatureTimestampToleranceSeconds() {
            // 未配置有效时间偏差时沿用五分钟窗口
            if (getSignature().getTimestampToleranceSeconds() == null) {
                return 300L;
            }

            return getSignature().getTimestampToleranceSeconds();
        }

        /**
         * 读取签名算法。
         * 读取用于生成和校验请求签名的算法配置。
         */
        public String getSignatureAlgorithm() {
            String algorithm = getSignature().getAlgorithm();

            // 未明确指定算法时使用 HmacSHA256
            if (algorithm == null || algorithm.isBlank()) {
                return "HmacSHA256";
            }

            return algorithm;
        }

        /**
         * 匹配路径。
         * 对照该认证方式配置的路径规则检查请求地址。
         */
        public boolean matchPath(String path) {
            // 开放接口认证关闭时跳过路径匹配
            if (!isEnabled()) {
                return false;
            }

            return Auth.matchPath(path, paths);
        }
    }

    /**
     * 约定开放接口携带应用标识、时间戳和签名的请求头名称。
     */
    @Data
    public static class Headers {
        // AppKey Header
        private String appKey = "X-App-Key";

        // Timestamp Header
        private String timestamp = "X-Timestamp";

        // Signature Header
        private String signature = "X-Signature";
    }

    /**
     * 定义开放接口签名算法和允许的请求时间偏差。
     */
    @Data
    public static class Signature {
        // 时间戳容忍度(秒)
        private Long timestampToleranceSeconds;

        // 签名算法
        private String algorithm;
    }
}

package org.pkaq.core.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import lombok.Data;

import java.util.List;

/**
 * jwt配置
 *
 * @author PKAQ
 */
@Data
@ConfigurationProperties("eva.jwt")
public class Jwt {
    /**
     * 签发人
     **/
    private String sign = "PKAQ";
    /**
     * 密匙
     **/
    @lombok.ToString.Exclude
    private String secret;
    /**
     * access token有效时间，默认 30 分钟
     **/
    private long alphaTtl = 30 * 60 * 1000;
    /**
     * refresh token有效时间, 30 天
     **/
    private long bravoTtl = java.time.Duration.ofDays(30).toMillis();
    /**
     * 可信任域
     **/
    private List<String> creditUrl;

    /**
     * 获取旧版拼写对应的密钥。
     *
     * @return JWT 密钥
     * @deprecated 请使用 {@link #getSecret()}
     * @see #getSecret()
     */
    @Deprecated
    public String getSecert() {
        return secret;
    }

    /**
     * 设置旧版拼写对应的密钥。
     *
     * @param secret JWT 密钥
     * @deprecated 请使用 {@link #setSecret(String)}
     * @see #setSecret(String)
     */
    @Deprecated
    public void setSecert(String secret) {
        this.secret = secret;
    }

}

package org.pkaq.eva.auth.jwt.util;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.KeyLengthException;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.core.exception.BizException;
import org.springframework.stereotype.Component;

/**
 * JWT 工具类
 *
 * @author PKAQ
 */
@Data
@Component
@Slf4j
@RequiredArgsConstructor
public class JwtUtil {
    // JWT 签发配置
    private final Jwt jwt;

    private static final String CLAIM_UID = "uid";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_PERM_VER = "permVer";
    private static final String CLAIM_TENANT_ID = "tenantId";
    private static final String CLAIM_SCHEMA_GENERATION = "schemaGeneration";
    private static final String CLAIM_TOKEN_TYPE = "typ";
    private static final String TOKEN_TYPE_ACCESS = "access";
    private static final String TOKEN_TYPE_REFRESH = "refresh";

    /**
     * 获取令牌策略。
     * 读取签名和有效期配置供凭据处理复用。
     */
    public Jwt jwtConfig() {
        return jwt;
    }

    /**
     * 生成密钥
     * 将配置中的密钥材料转换为签名算法需要的形式。
     */
    private byte[] generalKey() {
        return jwt.getSecret().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 获取用户ID
     * 从已解析的令牌声明读取用户编号。
     */
    public long getUid(String token) {
        try {
            final JWTClaimsSet claims = getClaimsFromToken(token);

            // 无法读取声明时返回无效用户编号
            if (claims == null) {
                return 0;
            }
            Object uidClaim = claims.getClaim(CLAIM_UID);

            // 直接读取数值类型的用户编号
            if (uidClaim instanceof Number num) {
                return num.longValue();
            }

            // 兼容文本形式的用户编号
            if (uidClaim != null) {
                return Long.parseLong(uidClaim.toString());
            }
            String jti = claims.getJWTID();

            // 兼容将用户编号保存在令牌标识中的旧格式
            if (jti != null) {
                return Long.parseLong(jti);
            }
        } catch (Exception e) {
            log.warn("获取用户ID失败", e);
        }
        return 0;
    }

    /**
     * 获取用户账号
     * 从身份声明提取登录时记录的账号名称。
     */
    public String getAccount(String token) {
        String uid = "";
        try {
            final JWTClaimsSet claims = getClaimsFromToken(token);

            // 从有效声明的主题中提取登录账号
            if (claims != null) {
                uid = claims.getSubject();
            }
        } catch (Exception e) {
            log.warn("获取用户账号失败", e);
        }
        return uid;
    }

    /**
     * 从Token中获取角色ID列表
     * 读取签发时写入的角色声明，不替代当前授权查询。
     */
    @SuppressWarnings("unchecked")
    public List<Long> getRoles(String token) {
        try {
            final JWTClaimsSet claims = getClaimsFromToken(token);

            // 无法读取令牌声明时不授予角色
            if (claims == null) {
                return Collections.emptyList();
            }
            List<Object> raw = (List<Object>) claims.getClaim(CLAIM_ROLES);

            // 将令牌中的角色声明转换成编号列表
            if (raw != null) {
                return raw.stream().map(o -> ((Number) o).longValue()).toList();
            }
        } catch (Exception e) {
            log.warn("从Token中获取角色失败", e);
        }
        return Collections.emptyList();
    }

    /**
     * 从Token中获取权限版本号
     * 用于和当前账号权限版本比较以识别旧令牌。
     */
    public long getPermVer(String token) {
        try {
            final JWTClaimsSet claims = getClaimsFromToken(token);

            // 令牌声明缺失时采用默认权限版本
            if (claims == null) {
                return 0;
            }
            Object val = claims.getClaim(CLAIM_PERM_VER);

            // 从数值声明中恢复权限版本
            if (val instanceof Number num) {
                return num.longValue();
            }
        } catch (Exception e) {
            log.warn("从Token中获取permVer失败", e);
        }
        return 0;
    }

    /**
     * 读取凭据所属租户。
     * 从租户声明确定后续账号核验范围。
     */
    public long getTenantId(String token) {
        return getLongClaim(token, CLAIM_TENANT_ID);
    }

    /**
     * 读取租户模式代次。
     * 用于识别数据库模式映射变化前签发的令牌。
     */
    public long getSchemaGeneration(String token) {
        return getLongClaim(token, CLAIM_SCHEMA_GENERATION);
    }

    /**
     * 获取服务端会话标识。
     * 定位同一用户在本设备上的独立登录。
     *
     * @param token JWT
     * @return 会话标识；Token 无效时返回 null
     */
    public String getSessionId(String token) {
        try {
            JWTClaimsSet claims = getClaimsFromToken(token);
            return claims == null ? null : claims.getJWTID();
        } catch (Exception exception) {
            log.warn("读取JWT会话标识失败", exception);
            return null;
        }
    }

    /**
     * 创建不可预测的会话标识。
     * 为本次登录生成新的随机标识。
     *
     * @return 会话标识
     */
    public String newSessionId() {
        return UUID.randomUUID().toString();
    }

    /**
     * 解析数值型声明。
     * 将指定声明统一转换为长整数供身份比对。
     */
    private long getLongClaim(String token, String claimName) {
        try {
            JWTClaimsSet claims = getClaimsFromToken(token);
            Object value = claims == null ? null : claims.getClaim(claimName);
            return value instanceof Number number ? number.longValue() : 0L;
        } catch (Exception exception) {
            log.warn("读取JWT声明失败: {}", claimName, exception);
            return 0L;
        }
    }

    /**
     * 获取jwt自定义属性
     * 通过签名校验后提取身份和期限信息。
     *
     * @param token jwt
     * @return 属性值
     */
    private JWTClaimsSet getClaimsFromToken(String token) {
        JWSObject jwsObject;
        JWTClaimsSet jwtClaimsSet = null;
        try {
            jwsObject = JWSObject.parse(token);

            JWSVerifier jwsVerifier = new MACVerifier(this.generalKey());

            // 拒绝算法不符或签名验证失败的声明
            if (!JWSAlgorithm.HS256.equals(jwsObject.getHeader().getAlgorithm()) || !jwsObject.verify(jwsVerifier)) {
                log.warn("Token签名校验失败");
                return null;
            }
            jwtClaimsSet = JWTClaimsSet.parse(jwsObject.getPayload().toJSONObject());
        } catch (ParseException | JOSEException e) {
            log.warn("解析Token失败", e);
        }

        return jwtClaimsSet;
    }

    /**
     * 构建JWT（兼容旧版调用）
     * 按访问期限写入身份、权限版本和设备会话。
     *
     * @param ttlMillis 有效时间，单位毫秒
     * @param username  username
     * @return jwt token
     */
    public String build(long ttlMillis, long userId, String username) {
        return build(ttlMillis, userId, username, null, 0, TOKEN_TYPE_ACCESS);
    }

    /**
     * 构建JWT（含角色和权限版本）
     * 按访问期限写入身份、权限版本和设备会话。
     *
     * @param ttlMillis 有效时间，单位毫秒
     * @param userId    用户ID
     * @param username  用户名
     * @param roleIds   角色ID列表
     * @param permVer   权限版本号
     * @return jwt token
     */
    public String build(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer) {
        return build(ttlMillis, userId, username, roleIds, permVer, TOKEN_TYPE_ACCESS);
    }

    /**
     * 构建访问令牌。
     * 按访问期限写入身份、权限版本和设备会话。
     */
    public String build(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer,
                        long tenantId, long schemaGeneration) {
        return build(ttlMillis, userId, username, roleIds, permVer, tenantId, schemaGeneration,
                newSessionId(), TOKEN_TYPE_ACCESS);
    }

    /**
     * 构建访问令牌。
     * 按访问期限写入身份、权限版本和设备会话。
     */
    public String build(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer,
                        long tenantId, long schemaGeneration, String sessionId) {
        return build(ttlMillis, userId, username, roleIds, permVer, tenantId, schemaGeneration,
                sessionId, TOKEN_TYPE_ACCESS);
    }

    /**
     * 构建刷新Token。
     * 标记刷新用途并设置独立的长期有效期限。
     *
     * @param ttlMillis 有效时间，单位毫秒
     * @param userId    用户ID
     * @param username  用户名
     * @param roleIds   角色ID列表
     * @param permVer   权限版本号
     * @return refresh token
     */
    public String buildRefreshToken(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer) {
        return build(ttlMillis, userId, username, roleIds, permVer, TOKEN_TYPE_REFRESH);
    }

    /**
     * 构建刷新令牌。
     * 标记刷新用途并设置独立的长期有效期限。
     */
    public String buildRefreshToken(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer,
                                    long tenantId, long schemaGeneration) {
        return build(ttlMillis, userId, username, roleIds, permVer, tenantId, schemaGeneration,
                newSessionId(), TOKEN_TYPE_REFRESH);
    }

    /**
     * 构建刷新令牌。
     * 标记刷新用途并设置独立的长期有效期限。
     */
    public String buildRefreshToken(long ttlMillis, long userId, String username, List<Long> roleIds, long permVer,
                                    long tenantId, long schemaGeneration, String sessionId) {
        return build(ttlMillis, userId, username, roleIds, permVer, tenantId, schemaGeneration,
                sessionId, TOKEN_TYPE_REFRESH);
    }

    /**
     * 构建指定类型的JWT。
     * 按访问期限写入身份、权限版本和设备会话。
     */
    private String build(long ttlMillis,
                         long userId,
                         String username,
                         List<Long> roleIds,
                         long permVer,
                         String tokenType) {
        return build(ttlMillis, userId, username, roleIds, permVer, 0L, 0L,
                newSessionId(), tokenType);
    }

    /**
     * 构建访问令牌。
     * 按访问期限写入身份、权限版本和设备会话。
     */
    private String build(long ttlMillis,
                         long userId,
                         String username,
                         List<Long> roleIds,
                         long permVer,
                         long tenantId,
                         long schemaGeneration,
                         String sessionId,
                         String tokenType) {
        return signUntil(new Date(System.currentTimeMillis() + ttlMillis), userId, username, roleIds, permVer,
                tenantId, schemaGeneration, sessionId, tokenType);
    }

    /**
     * 按指定的绝对截止时间签发同一设备会话的后继凭据。
     * 写入凭据用途和身份声明，避免续签时重置长期期限。
     */
    public String signUntil(Date deadline, long userId, String username, List<Long> roleIds, long permVer,
                            long tenantId, long schemaGeneration, String sessionId, String tokenType) {
        // 截止时间已过时禁止签发新令牌
        if (deadline == null || !deadline.after(new Date())) {
            throw new IllegalArgumentException("令牌到期时间必须晚于当前时间");
        }
        MACSigner macSigner = null;
        try {
            macSigner = new MACSigner(this.generalKey());
        } catch (KeyLengthException e) {
            log.warn("生成Token失败", e);
        }

        var builder = new JWTClaimsSet.Builder()
                .issueTime(new Date())
                .issuer(this.jwtConfig().getSign())
                .subject(username)
                .jwtID(sessionId)
                // 同一秒内轮换仍须生成不同的签名凭据。
                .claim("nonce", UUID.randomUUID().toString())
                .claim(CLAIM_UID, userId)
                .claim(CLAIM_TENANT_ID, tenantId)
                .claim(CLAIM_SCHEMA_GENERATION, schemaGeneration)
                .claim(CLAIM_TOKEN_TYPE, tokenType)
                .expirationTime(deadline);

        // 用户有角色时才写入角色声明
        if (roleIds != null && !roleIds.isEmpty()) {
            builder.claim(CLAIM_ROLES, roleIds);
        }

        // 仅将有效的权限版本写入令牌
        if (permVer >= 0) {
            builder.claim(CLAIM_PERM_VER, permVer);
        }

        JWTClaimsSet claimsSet = builder.build();

        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claimsSet);
        try {
            signedJWT.sign(macSigner);
        } catch (JOSEException e) {
            log.warn("签名Token失败", e);
        }

        return signedJWT.serialize();
    }

    /**
     * 验证token
     * 检查签名和有效时间，拒绝无效凭据。
     *
     * @param jwtToken token值
     * @return 验证结果
     */
    public boolean valid(String jwtToken) throws BizException {
        // 空令牌不能建立登录身份
        if (jwtToken == null || jwtToken.isBlank()) {
            return false;
        }
        try {
            JWSObject jwsObject = JWSObject.parse(jwtToken);
            JWSVerifier jwsVerifier = new MACVerifier(this.generalKey());

            // 仅接受约定算法且签名有效的令牌
            if (!JWSAlgorithm.HS256.equals(jwsObject.getHeader().getAlgorithm()) || !jwsObject.verify(jwsVerifier)) {
                return false;
            }
            JWTClaimsSet claimsSet = JWTClaimsSet.parse(jwsObject.getPayload().toJSONObject());

            // 拒绝缺失有效账号主题的令牌
            if (claimsSet == null || claimsSet.getSubject() == null || "-".equals(claimsSet.getSubject())) {
                return false;
            }

            Date now = new Date();
            Date notBefore = claimsSet.getNotBeforeTime();
            Date expiration = claimsSet.getExpirationTime();

            // 尚未到生效时间的令牌不能使用
            if (notBefore != null && notBefore.after(now)) {
                return false;
            }

            // 缺少过期时间或已经过期的令牌无效
            if (expiration == null || !expiration.after(now)) {
                return false;
            }
            return this.jwtConfig().getSign().equals(claimsSet.getIssuer());
        } catch (JOSEException | ParseException e) {
            log.warn("验证Token失败", e);
        }
        return false;
    }

    /**
     * 判断是否为access token。
     * 核对令牌用途，防止刷新凭据用于业务请求。
     */
    public boolean isAccessToken(String token) {
        return TOKEN_TYPE_ACCESS.equals(getTokenType(token));
    }

    /**
     * 判断是否为refresh token。
     * 核对令牌用途，禁止访问令牌直接续签。
     */
    public boolean isRefreshToken(String token) {
        return TOKEN_TYPE_REFRESH.equals(getTokenType(token));
    }

    /**
     * 获取Token类型。
     * 读取签发时标注的访问或刷新类型。
     */
    private String getTokenType(String token) {
        JWTClaimsSet claims = getClaimsFromToken(token);

        // 无法取得声明时不推断令牌类型
        if (claims == null) {
            return null;
        }
        Object tokenType = claims.getClaim(CLAIM_TOKEN_TYPE);
        return tokenType == null ? null : tokenType.toString();
    }

    /**
     * 获取签发时间
     * 提取签发声明供会话时间展示和核验。
     */
    public Date getIssuedAt(String token) {
        JWTClaimsSet claims = this.getClaimsFromToken(token);
        return claims == null ? null : claims.getIssueTime();
    }

    /**
     * 获取过期时间
     * 从过期声明确定会话或续签可使用的最晚时间。
     */
    public Date getExpirationDateFromToken(String token) {
        JWTClaimsSet claims = this.getClaimsFromToken(token);
        return claims == null ? null : claims.getExpirationTime();
    }
}

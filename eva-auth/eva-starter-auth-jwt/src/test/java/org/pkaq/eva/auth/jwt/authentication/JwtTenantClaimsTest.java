package org.pkaq.eva.auth.jwt.authentication;

import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JWT租户声明兼容性测试。
 *
 * @author PKAQ
 */
class JwtTenantClaimsTest {

    @Test
    void accessAndRefreshTokensOmitNotBeforeAndKeepIssueAndExpiryTimes() throws ParseException {
        JwtUtil jwt = new JwtUtil(config());
        String access = jwt.build(60_000L, 11L, "admin", List.of(), 0L);
        String refresh = jwt.buildRefreshToken(60_000L, 11L, "admin", List.of(), 0L);

        for (String token : List.of(access, refresh)) {
            var claims = SignedJWT.parse(token).getJWTClaimsSet();
            assertFalse(claims.getClaims().containsKey("nbf"));
            assertNotNull(claims.getIssueTime());
            assertTrue(claims.getExpirationTime().after(claims.getIssueTime()));
            assertTrue(jwt.valid(token));
        }
    }

    @Test
    void repeatedSigningKeepsIdentityAndDeadlineButIssuesUniqueCredentials() {
        JwtUtil jwt = new JwtUtil(config());
        var deadline = new java.util.Date(((System.currentTimeMillis() / 1000) + 120) * 1000);
        String first = jwt.signUntil(deadline, 11L, "admin", List.of(3L), 5L, 7L, 9L, "web-1", "refresh");
        String next = jwt.signUntil(deadline, 11L, "admin", List.of(3L), 5L, 7L, 9L, "web-1", "refresh");
        org.junit.jupiter.api.Assertions.assertNotEquals(first, next);
        assertTrue(jwt.valid(next));
        assertEquals(7L, jwt.getTenantId(next));
        assertEquals(9L, jwt.getSchemaGeneration(next));
        assertEquals("web-1", jwt.getSessionId(next));
        assertEquals(deadline, jwt.getExpirationDateFromToken(next));
    }

    @Test
    void shouldUseSameExplicitSessionForAccessAndRefreshTokens() {
        JwtUtil jwtUtil = new JwtUtil(config());

        String accessToken = jwtUtil.build(60_000L, 11L, "admin", List.of(3L), 5L,
                7L, 9L, "web-1");
        String refreshToken = jwtUtil.buildRefreshToken(60_000L, 11L, "admin", List.of(3L), 5L,
                7L, 9L, "web-1");

        assertTrue(jwtUtil.isAccessToken(accessToken));
        assertTrue(jwtUtil.isRefreshToken(refreshToken));
        assertEquals("web-1", jwtUtil.getSessionId(accessToken));
        assertEquals("web-1", jwtUtil.getSessionId(refreshToken));
    }

    @Test
    void shouldKeepLegacyBuilderAsPlatformIdentity() {
        JwtUtil jwtUtil = new JwtUtil(config());
        String token = jwtUtil.build(60_000L, 11L, "admin", List.of(), 0L);

        assertEquals(0L, jwtUtil.getTenantId(token));
        assertEquals(0L, jwtUtil.getSchemaGeneration(token));
    }

    private Jwt config() {
        Jwt jwt = new Jwt();
        jwt.setSecret("01234567890123456789012345678901");
        jwt.setSign("eva-test");
        jwt.setAlphaTtl(60_000L);
        return jwt;
    }
}

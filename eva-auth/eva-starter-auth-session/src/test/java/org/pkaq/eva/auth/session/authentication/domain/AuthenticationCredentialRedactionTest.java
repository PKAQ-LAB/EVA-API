package org.pkaq.eva.auth.session.authentication.domain;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.adapter.user.entity.AuthUserEntity;
import org.pkaq.eva.core.util.json.JsonUtil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 内部认证投影和登录详情均不得在JSON及诊断文本中泄露密码哈希。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
class AuthenticationCredentialRedactionTest {
    private static final String TEST_CREDENTIAL = "fixed-test-password-hash";

    @Test
    void internalAccountEntityHidesCredentialButPreservesAuthenticationAccess() {
        AuthUserEntity entity = new AuthUserEntity();
        entity.setAccount("demo");
        entity.setPassword(TEST_CREDENTIAL);
        assertEquals(TEST_CREDENTIAL, entity.getPassword());
        assertFalse(entity.toString().contains(TEST_CREDENTIAL));
        assertFalse(JsonUtil.toJson(entity).contains(TEST_CREDENTIAL));
    }

    @Test
    void jwtUserDetailHidesCredentialButPreservesAuthenticationAccess() {
        AccountDetails detail = new AccountDetails(7L, "demo", 0L, TEST_CREDENTIAL,
                null, "昵称", "昵称", false, List.of());
        assertEquals(TEST_CREDENTIAL, detail.getPassword());
        assertFalse(detail.toString().contains(TEST_CREDENTIAL));
        assertFalse(JsonUtil.toJson(detail).contains(TEST_CREDENTIAL));
    }
}

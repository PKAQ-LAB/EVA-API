package org.pkaq.eva.auth.session.adapter.redis;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.session.model.SessionKey;
import static org.junit.jupiter.api.Assertions.*;

/** HTTP 输入只接受 Spring Session 生成的规范 ID。 */
class RedisSessionStoreTest {
    @Test
    void acceptsCanonicalUuidOnly() {
        var key = SessionKey.create();
        assertEquals(key.wireValue(), SessionKey.parse(key.wireValue()).wireValue());
        assertNull(SessionKey.parse(null));
        assertNull(SessionKey.parse("1-2-3-4-5"));
        assertNull(SessionKey.parse(key.wireValue() + " "));
        assertFalse(key.toString().contains(key.wireValue()));
    }
}

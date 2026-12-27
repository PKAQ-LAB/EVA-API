package org.pkaq.eva.auth.jwt.adapter.redis;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.jwt.util.CacheTokenUtil;
import org.pkaq.eva.auth.jwt.util.JwtUtil;
import org.pkaq.eva.cache.config.EvaCacheProperties;
import org.pkaq.eva.cache.config.RedisConfiguration;
import org.pkaq.eva.web.client.ClientInfoResolver;
import org.pkaq.eva.web.properties.EvaWebProperties;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 使用独立本机 Redis 验证真实序列化、跨实例轮换与撤销；只处理本测试创建的会话。 */
@EnabledIfEnvironmentVariable(named = "EVA_TEST_REDIS_PORT", matches = "[0-9]+")
class JwtRotationRedisTest {
    @Test
    void oneRefreshWinsAndNeitherTouchNorRefreshRestoresDeletedSession() throws Exception {
        var factory = new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("EVA_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        Jwt properties = new Jwt();
        properties.setSecret("synthetic-test-key-used-only-with-local-fixtures");
        var jwt = new JwtUtil(properties);
        String sid = jwt.newSessionId();
        var serializer = new RedisConfiguration(new EvaCacheProperties());
        var first = new CacheTokenUtil(jwt, new RedisSessionStore(serializer.redisTemplate(factory)),
                new ClientInfoResolver(new EvaWebProperties()), properties, 60L);
        var second = new CacheTokenUtil(jwt, new RedisSessionStore(serializer.redisTemplate(factory)),
                new ClientInfoResolver(new EvaWebProperties()), properties, 60L);
        long user = 81L;
        long tenant = 0L;
        String initial = jwt.build(60_000L, user, "fixture", List.of(), 0, tenant, 0, sid);
        String original = jwt.buildRefreshToken(120_000L, user, "fixture", List.of(), 0, tenant, 0, sid);
        var expires = jwt.getExpirationDateFromToken(original);
        var payload = first.buildCacheValue(new MockHttpServletRequest("POST", "/auth/login"), user, initial, original);
        try (var pool = Executors.newFixedThreadPool(2)) {
            first.saveToken(tenant, user, sid, payload);
            assertFalse(second.rotate(tenant, user, sid, "web", original, initial, original));
            // 合成已过期 AT 的会话时间，避免实时时钟使并发测试不稳定。
            payload.put("refreshAfter", System.currentTimeMillis() - 1);
            first.saveToken(tenant, user, sid, payload);
            assertFalse(first.matchesChannelToken(tenant, user, sid, "native", original, true));
            var barrier = new CountDownLatch(2);
            Callable<Boolean> refresh = () -> {
                barrier.countDown();
                barrier.await();
                String next = jwt.signUntil(expires, user, "fixture", List.of(), 0, tenant, 0, sid, "refresh");
                return second.rotate(tenant, user, sid, "web", original, initial, next);
            };
            var a = pool.submit(refresh);
            var b = pool.submit(refresh);
            assertNotEquals(a.get(), b.get());
            var stored = (java.util.Map<?, ?>) first.getToken(tenant, user, sid);
            assertEquals(expires.getTime(), ((Number) stored.get("sessionExpireAt")).longValue());
            assertEquals(payload.get("loginTime"), stored.get("loginTime"));
            assertFalse(first.matchesChannelToken(tenant, user, sid, "web", original, true));
            assertEquals(-1, first.revoke(tenant, user, sid, "web", "unrelated", true));
            assertEquals(-1, first.revoke(tenant, user, sid, "native", initial, false));
            assertEquals(1, first.revoke(tenant, user, sid, "web", initial, false));
            assertEquals(0, first.revoke(tenant, user, sid, "web", initial, false));
            second.touchSession(tenant, user, sid);
            assertFalse(second.rotate(tenant, user, sid, "web", original, initial, original));
            assertNull(first.getToken(tenant, user, sid));
        } finally {
            first.removeToken(tenant, user, sid);
            factory.destroy();
        }
    }
}

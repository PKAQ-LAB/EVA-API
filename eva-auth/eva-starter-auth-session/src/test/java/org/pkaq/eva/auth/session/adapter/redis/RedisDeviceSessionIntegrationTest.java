package org.pkaq.eva.auth.session.adapter.redis;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.SessionFixtures;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionKey;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** 两个独立应用连接共享的临时 Redis，覆盖真实 Spring Session 数据结构与生命周期。 */
@EnabledIfEnvironmentVariable(named = "EVA_TEST_SESSION_REDIS_PORT", matches = "[0-9]+")
class RedisDeviceSessionIntegrationTest {
    @Test
    void separateInstancesRotateOnceAndHonorRevocation() throws Exception {
        int port = Integer.parseInt(System.getenv("EVA_TEST_SESSION_REDIS_PORT"));
        var firstFactory = new LettuceConnectionFactory("127.0.0.1", port);
        var secondFactory = new LettuceConnectionFactory("127.0.0.1", port);
        firstFactory.afterPropertiesSet();
        secondFactory.afterPropertiesSet();
        var redis = new StringRedisTemplate(firstFactory);
        long tenant = ThreadLocalRandom.current().nextLong(1_000_000, Long.MAX_VALUE);
        long user = 9_007_199_254_740_993L;
        try {
            var config = new AuthConfig();
            var policy = config.getAuth().getSession();
            policy.setRotationInterval(Duration.ofMillis(20));
            policy.setIdleTimeout(Duration.ofSeconds(8));
            policy.setAbsoluteTimeout(Duration.ofSeconds(15));
            var first = new RedisSessionStore(redis, config);
            var second = new RedisSessionStore(new StringRedisTemplate(secondFactory), config);
            var profile = SessionFixtures.read("synthetic", tenant, user, 0).session().profile();
            var created = first.create("native", tenant, user, 7, 3, profile);
            var key = created.issued();
            String redisKey = "eva:{spring-session}:sessions:" + key.wireValue();
            assertTrue(redis.opsForHash().hasKey(redisKey, "creationTime"));
            assertTrue(redis.opsForHash().hasKey(redisKey, "sessionAttr:identity"));
            assertTrue(redis.getExpire(redisKey) > 0);
            assertEquals(user, second.read(key, "native").session().userId());
            assertFalse(second.read(key, "web").valid());
            assertFalse(second.read(SessionKey.parse(created.session().id()), "native").valid());
            assertEquals(List.of(created.session().id()), second.list(tenant).stream().map(SessionRecord::id).toList());
            var markerKeys = List.of("eva:{spring-session}:revocations:t:" + tenant,
                    "eva:{spring-session}:revocations:u:" + tenant + ":" + user);
            for (String marker : markerKeys) {
                long ttl = redis.getExpire(marker, TimeUnit.MILLISECONDS);
                assertTrue(ttl > 8_000 && ttl <= 15_000);
            }
            policy.setIdleTimeout(Duration.ofSeconds(1));
            policy.setAbsoluteTimeout(Duration.ofSeconds(2));
            var shorter = second.create("native", tenant, user, 7, 3, profile);
            for (String marker : markerKeys) {
                assertTrue(redis.getExpire(marker, TimeUnit.MILLISECONDS) > 2_000);
            }
            assertNotNull(first.revoke(shorter.issued(), "native"));
            assertTrue(second.read(key, "native").valid());
            policy.setIdleTimeout(Duration.ofSeconds(8));
            policy.setAbsoluteTimeout(Duration.ofSeconds(15));
            Thread.sleep(30);
            try (var executor = Executors.newFixedThreadPool(5)) {
                var work = new ArrayList<Callable<SessionDecision>>();
                for (var node : List.of(first, second, first, second, first)) {
                    work.add(() -> node.rotate(key, "native"));
                }
                var winners = new ArrayList<SessionDecision>();
                for (var future : executor.invokeAll(work)) {
                    var result = future.get();
                    if (result.valid()) {
                        assertEquals("rotated", result.status());
                        winners.add(result);
                    } else {
                        assertNull(result.issued());
                    }
                }
                assertEquals(1, winners.size());
                var next = winners.getFirst().issued();
                var current = second.read(next, "native").session();
                assertEquals(2, current.generation());
                assertEquals(created.session().id(), current.id());
                assertEquals(created.session().created(), current.created());
                assertEquals(created.session().absolute(), current.absolute());
                assertEquals(7, current.permVer());
                assertEquals(3, current.schemaGeneration());
                assertNull(first.revoke(key, "native"));
                assertFalse(first.touch(key, "native").valid());
                assertFalse(Boolean.TRUE.equals(redis.hasKey(redisKey)));
                assertNull(first.revoke(next, "web"));
                assertNotNull(first.revoke(next, "native"));
                assertFalse(second.touch(next, "native").valid());
            }
            var one = first.create("web", tenant, user, 7, 3, profile);
            var peer = second.create("web", tenant, user + 1, 2, 3, profile);
            second.removeUser(tenant, user);
            assertFalse(first.read(one.issued(), "web").valid());
            assertFalse(second.rotate(one.issued(), "web").valid());
            var replacement = first.create("web", tenant, user, 7, 3, profile);
            assertTrue(second.read(replacement.issued(), "web").valid());
            assertFalse(second.read(one.issued(), "web").valid());
            assertTrue(first.read(peer.issued(), "web").valid());
            first.removeTenant(tenant);
            assertFalse(second.read(peer.issued(), "web").valid());
            verifyLimits(first, config, tenant, user, profile);
        } finally {
            var prefix = "eva:{spring-session}:revocations:";
            redis.delete(List.of(prefix + "u:" + tenant + ":" + user, prefix + "u:" + tenant + ":" + (user + 1),
                    prefix + "t:" + tenant));
            secondFactory.destroy();
            firstFactory.destroy();
        }
    }

    private void verifyLimits(RedisSessionStore store, AuthConfig config, long tenant, long user,
                              SessionRecord.Profile profile) throws InterruptedException {
        var policy = config.getAuth().getSession();
        policy.setIdleTimeout(Duration.ofSeconds(2));
        policy.setAbsoluteTimeout(Duration.ofSeconds(3));
        var inactive = store.create("web", tenant, user, 0, 0, profile);
        var active = store.create("web", tenant, user, 0, 0, profile);
        Thread.sleep(1200);
        assertEquals(inactive.session().expires(), store.read(inactive.issued(), "web").session().expires());
        var touched = store.touch(active.issued(), "web");
        assertEquals(active.session().absolute(), touched.session().expires());
        Thread.sleep(950);
        assertFalse(store.read(inactive.issued(), "web").valid());
        assertTrue(store.touch(active.issued(), "web").valid());
        Thread.sleep(1000);
        assertFalse(store.touch(active.issued(), "web").valid());
    }
}

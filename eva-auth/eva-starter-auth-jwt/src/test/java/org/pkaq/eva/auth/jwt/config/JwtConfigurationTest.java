package org.pkaq.eva.auth.jwt.config;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.jwt.properties.Jwt;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.properties.EvaPropertiesConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtConfigurationTest {
    private static final String SECRET = "eva.jwt.secret=only-for-this-local-unit-test-32-bytes";

    @Test
    void bindsPublishedJwtKeysAndPathRules() {
        try (var context = start(SECRET, "eva.jwt.alpha-ttl=2000", "eva.jwt.bravo-ttl=10000",
                "eva.auth.jwt.paths[0]=/sys/**", "eva.auth.session.rotation-interval=0s")) {
            Jwt settings = context.getBean(Jwt.class);
            assertEquals(2000, settings.getAlphaTtl());
            assertEquals(10000, settings.getBravoTtl());
            var auth = context.getBean(AuthConfig.class).getAuth();
            var access = context.getBean(JwtAccessProperties.class);
            assertTrue(access.matches(auth, "/sys/role"));
            assertFalse(access.matches(auth, "/public"));
        }
    }

    @Test
    void refusesMissingSecretInvalidLifetimeAndNoActiveMechanism() {
        assertThrows(IllegalStateException.class, () -> start());
        assertThrows(IllegalStateException.class, () -> start("eva.jwt.secret=short"));
        assertThrows(IllegalStateException.class, () -> start(SECRET, "eva.jwt.alpha-ttl=999"));
        assertThrows(IllegalStateException.class, () -> start(SECRET, "eva.jwt.bravo-ttl=1000"));
        assertThrows(IllegalStateException.class, () -> start("eva.auth.jwt.enabled=false",
                "eva.auth.open-api.enabled=false"));
    }

    @Test
    void openApiOnlyCanStartWithoutSigningKey() {
        try (var context = start("eva.auth.jwt.enabled=false", "eva.auth.open-api.enabled=true")) {
            assertFalse(context.getBean(JwtAccessProperties.class).isEnabled());
        }
    }

    private AnnotationConfigApplicationContext start(String... properties) {
        var context = new AnnotationConfigApplicationContext();
        TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context, properties);
        context.register(EvaPropertiesConfiguration.class, JwtConfiguration.class);
        try {
            context.refresh();
            return context;
        } catch (RuntimeException failure) {
            context.close();
            throw failure;
        }
    }
}

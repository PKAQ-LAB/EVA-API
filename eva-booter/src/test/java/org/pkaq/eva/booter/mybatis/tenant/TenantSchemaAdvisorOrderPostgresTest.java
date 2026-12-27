package org.pkaq.eva.booter.mybatis.tenant;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.properties.TenantProperties;
import org.pkaq.eva.booter.test.PostgresInstanceEvidence;
import org.pkaq.eva.mybatis.tenant.TenantRoutingOrder;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.tenant.TenantSchemaResolver;
import org.pkaq.eva.mybatis.tenant.TenantSchemaRouter;
import org.pkaq.eva.mybatis.tenant.TenantSchemaTransactionalAspect;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 使用真实 Spring 代理链验证事务和租户 schema 路由顺序。
 *
 * @author PKAQ
 */
class TenantSchemaAdvisorOrderPostgresTest {
    private static final String TEST_PROFILE = "tenant-schema-advisor-order-test";

    @Test
    void startsTransactionBeforeRoutingAndRestoresSearchPathAfterInvocation() throws Exception {
        try (EmbeddedPostgres postgres = EmbeddedPostgres.builder()
                .setServerConfig("listen_addresses", "127.0.0.1").start()) {
            DataSource dataSource = postgres.getPostgresDatabase();
            PostgresInstanceEvidence.capture(dataSource, "advisor-order");
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
            jdbcTemplate.execute("CREATE SCHEMA tenant_101");
            ProxyTestConfiguration.dataSource = dataSource;

            try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
                context.getEnvironment().setActiveProfiles(TEST_PROFILE);
                context.register(ProxyTestConfiguration.class);
                context.refresh();
                ProbeService service = context.getBean(ProbeService.class);
                ProbeResult[] result = new ProbeResult[1];
                CurrentUser user = new CurrentUser().setTenantId(101L);
                UserContext.runWith(user, () -> result[0] = service.probe());

                assertTrue(result[0].transactionActive());
                assertEquals("tenant_101", result[0].schema());
                assertEquals("public", jdbcTemplate.queryForObject("SELECT current_schema()", String.class));
            } finally {
                ProxyTestConfiguration.dataSource = null;
            }
        }
    }

    @TestConfiguration
    @Profile(TEST_PROFILE)
    @EnableAspectJAutoProxy
    @EnableTransactionManagement(order = TenantRoutingOrder.TRANSACTION)
    static class ProxyTestConfiguration {
        private static DataSource dataSource;

        @Bean
        DataSource dataSource() {
            return dataSource;
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        EvaConfig evaConfig() {
            EvaConfig config = new EvaConfig();
            TenantProperties tenant = new TenantProperties();
            tenant.setEnable(true);
            tenant.setMode(TenantProperties.MODE_SCHEMA);
            tenant.setCoreSchema("public");
            config.setTenant(tenant);
            return config;
        }

        @Bean
        TenantSchemaResolver tenantSchemaResolver() {
            return tenantId -> "tenant_" + tenantId;
        }

        @Bean
        TenantSchemaRouter tenantSchemaRouter(DataSource source,
                                               EvaConfig config,
                                               TenantSchemaResolver resolver) {
            return new TenantSchemaRouter(source, config, resolver);
        }

        @Bean
        TenantSchemaTransactionalAspect tenantSchemaTransactionalAspect(TenantSchemaRouter router) {
            return new TenantSchemaTransactionalAspect(router);
        }

        @Bean
        ProbeService probeService(JdbcTemplate template) {
            return new ProbeService(template);
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource source) {
            return new JdbcTemplate(source);
        }
    }

    static class ProbeService {
        private final JdbcTemplate jdbcTemplate;

        ProbeService(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Transactional(readOnly = true)
        @TenantSchema
        public ProbeResult probe() {
            return new ProbeResult(
                    TransactionSynchronizationManager.isActualTransactionActive(),
                    jdbcTemplate.queryForObject("SELECT current_schema()", String.class));
        }
    }

    record ProbeResult(boolean transactionActive, String schema) {
    }
}

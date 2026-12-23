package org.pkaq.core.auth;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.pkaq.core.auth.adapter.mybatis.role.entity.AuthRoleEntity;
import org.pkaq.core.auth.adapter.mybatis.role.mapper.AuthRoleMapper;
import org.pkaq.core.auth.adapter.mybatis.role.service.MybatisPermissionSnapshotQuery;
import org.pkaq.core.auth.adapter.mybatis.role.service.MybatisPostEligibilityQuery;
import org.pkaq.core.auth.adapter.tenant.TenantAuthRoutingService;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.spi.model.AccountSnapshot;
import org.pkaq.core.constant.PlatformCapabilities;
import org.pkaq.core.context.UserContext;
import org.pkaq.core.mybatis.tenant.TenantSchemaRouter;
import org.pkaq.core.mybatis.tenant.TrustedTenantSchemaResolver;
import org.pkaq.core.properties.EvaConfig;
import org.pkaq.core.tenant.TenantContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 从真实角色映射到请求身份验证单体、平台和租户的管理资格。
 * 各用例使用独立的临时数据库，避免角色变更和租户路由影响其他请求。
 */
class AdministratorScopePostgresTest {
    // 本用例独占的数据库实例
    private EmbeddedPostgres postgres;

    // 管理资格与租户隔离采用的部署配置
    private final EvaConfig config = new EvaConfig();

    // 临时账号和授权数据的维护入口
    private JdbcTemplate database;

    // 私有库初始化与认证查询共用的事务管理器
    private TransactionTemplate transaction;

    // 使用正式角色映射与租户路由构建请求身份
    private AuthPermissionContextService permissions;

    /**
     * 创建零租户的有效管理员。
     * 让正式角色查询和租户路由共用数据源，只有可选的用户资料返回空值。
     */
    @BeforeEach
    void prepareDatabase() throws Exception {
        postgres = EmbeddedPostgres.builder().setServerConfig("listen_addresses", "127.0.0.1").setPort(0).start();
        DataSource source = postgres.getPostgresDatabase();
        database = new JdbcTemplate(source);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        database.execute("""
                CREATE TABLE sys_account(id bigint PRIMARY KEY, deleted bigint, frozen integer, tenant_id bigint);
                CREATE TABLE sys_role(id bigint PRIMARY KEY, deleted bigint, frozen integer, tenant_id bigint,
                    name text, code text, data_scope text, data_org_ids text, data_post_ids text);
                CREATE TABLE sys_roleuser_ref(role_id bigint, user_id bigint);
                INSERT INTO sys_account VALUES (7, 0, 0, 0);
                INSERT INTO sys_role VALUES (11, 0, 9999, 0, '系统管理员', 'ROLE_ADMIN', '0000', NULL, NULL);
                INSERT INTO sys_roleuser_ref VALUES (11, 7);
                """);
        config.getResourcePermission().setEnable(true);
        config.getTenant().setCoreSchema("public");
        config.getTenant().setStandaloneSchema("public");
        var resolver = new TrustedTenantSchemaResolver(database, config);
        var schemaRouter = new TenantSchemaRouter(source, config, resolver);
        var router = new TenantAuthRoutingService(transaction, schemaRouter, config);
        var roles = new MybatisPermissionSnapshotQuery(roleMapper(source),
                new MybatisPostEligibilityQuery(database, config));
        permissions = new AuthPermissionContextService(config, roles, router, accountId -> null);
    }

    /**
     * 释放临时数据库。
     * 即使初始化未完成也只关闭本用例已启动的实例。
     */
    @AfterEach
    void closeDatabase() throws Exception {
        // 启动失败时没有可关闭的本地实例
        if (null != postgres) {
            postgres.close();
        }
    }

    /**
     * 区分单体与平台角色并验证撤权。
     * 同一账号切换部署模式时只有平台授予跨租户能力，解除角色关系后下一次请求失去管理资格。
     */
    @Test
    void distinguishPlatformAndRevoke() {
        assertIdentity(0L, true, false, false);
        config.setMode("platform");
        assertIdentity(0L, true, true, false);
        database.update("DELETE FROM sys_roleuser_ref WHERE user_id = 7");
        assertIdentity(0L, false, false, false);
        database.update("INSERT INTO sys_role(id, deleted, frozen, tenant_id, code) VALUES (12, 0, 0, 0, 'reader')");
        database.update("INSERT INTO sys_roleuser_ref VALUES (12, 7)");
        var reader = permissions.buildUser(7L, 0L, "demo", new AccountSnapshot());
        UserContext.runWith(reader, () -> {
            assertTrue(UserContext.hasRole("ROLE_READER"));
            assertFalse(UserContext.isAdmin());
            assertFalse(UserContext.hasCapability(PlatformCapabilities.TENANT_INSPECT));
        });
    }

    /**
     * 排除同名、无效及跨租户的管理员授权。
     * 分别修改账号和角色状态，确认每种异常都能独立阻止平台能力进入请求。
     */
    @Test
    void rejectInvalidMembership() {
        config.setMode("platform");

        // 角色前缀补齐与大小写转换不能把其他原始编码变成系统管理员
        for (String code : List.of("ADMIN", "ROLE_admin", "TENANT_ADMIN", "ROLE_TENANT_ADMIN")) {
            database.update("UPDATE sys_role SET code = ?", code);
            assertIdentity(0L, false, false, false);
        }
        database.update("UPDATE sys_role SET code = 'ROLE_ADMIN', frozen = 0");
        assertIdentity(0L, true, true, false);

        // 账号和角色任一侧失效都必须取消资格，恢复有效状态后重新加载
        for (String table : List.of("sys_account", "sys_role")) {
            // 分别证明冻结、逻辑删除和租户归属不匹配均会阻断授权
            for (String column : List.of("frozen", "deleted", "tenant_id")) {
                database.update("UPDATE " + table + " SET " + column + " = 1");
                assertIdentity(0L, false, false, false);
                database.update("UPDATE " + table + " SET " + column + " = 0");
                assertIdentity(0L, true, true, false);
            }
        }
    }

    /**
     * 核对真实租户库的内置管理角色。
     * 正租户只接受受保护的本地管理员，任一私有授权表缺失时拒绝搜索路径中的同名核心表。
     */
    @Test
    void rejectCoreSchemaFallback() throws Exception {
        config.setMode("saas");
        config.getTenant().setEnable(true);
        config.getTenant().setMode("schema");
        database.execute("""
                CREATE SCHEMA tenant_demo;
                CREATE TABLE sys_tenant(id bigint, schema_name text, deleted bigint, frozen integer);
                INSERT INTO sys_tenant VALUES (23, 'tenant_demo', 0, 0);
                UPDATE sys_role SET code = 'TENANT_ADMIN';
                """);
        String migration = new ClassPathResource("db/tenant-migration/V1__TENANT_SCHEMA_BASE.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        transaction.executeWithoutResult(status -> {
            database.execute("SET LOCAL search_path TO tenant_demo");
            database.execute(migration);
            database.update("INSERT INTO sys_account(id) VALUES (7)");
            database.update("INSERT INTO sys_role(id, code, frozen) VALUES (11, 'TENANT_ADMIN', 9999)");
            database.update("INSERT INTO sys_roleuser_ref(role_id, user_id) VALUES (11, 7)");
        });
        assertIdentity(23L, true, false, true);
        config.setMode("platform");
        assertIdentity(23L, true, false, true);
        database.update("UPDATE tenant_demo.sys_role SET frozen = 0");
        assertIdentity(23L, false, false, false);
        database.update("UPDATE tenant_demo.sys_role SET frozen = 9999");

        // 租户自定义编码不能冒充平台或租户内置管理员
        for (String code : List.of("ROLE_ADMIN", "ROLE_TENANT_ADMIN", "tenant_admin")) {
            database.update("UPDATE tenant_demo.sys_role SET code = ?", code);
            assertIdentity(23L, false, false, false);
        }
        database.update("UPDATE tenant_demo.sys_role SET code = 'TENANT_ADMIN'");

        // 每次让一张私有表暂时不可见，模拟核心库存在相同账号与角色的情况
        for (String table : List.of("sys_account", "sys_role", "sys_roleuser_ref")) {
            database.execute("ALTER TABLE tenant_demo." + table + " RENAME TO unavailable");
            assertIdentity(23L, false, false, false);
            database.execute("ALTER TABLE tenant_demo.unavailable RENAME TO " + table);
            assertIdentity(23L, true, false, true);
        }
    }

    /**
     * 从数据库重建当前请求并断言权限边界。
     * 同时核验角色编码、管理范围、跨租户能力以及调用结束后的作用域恢复。
     */
    private void assertIdentity(long tenantId, boolean admin, boolean platform, boolean tenant) {
        var user = permissions.buildUser(7L, tenantId, "demo", new AccountSnapshot());
        UserContext.runWith(user, () -> {
            assertEquals(admin, UserContext.isAdmin());
            assertEquals(platform, UserContext.isPlatformAdmin());
            assertEquals(tenant, UserContext.isTenantAdmin());
            assertEquals(admin && !tenant, UserContext.hasRole("ROLE_ADMIN"));
            assertEquals(tenant, UserContext.hasRole("ROLE_TENANT_ADMIN"));
            assertEquals(platform, UserContext.hasCapability(PlatformCapabilities.TENANT_INSPECT));
        });
        assertFalse(UserContext.isAdmin());
        assertNull(TenantContext.tenantId());
        assertNull(TenantContext.schemaName());
    }

    /**
     * 装配生产使用的角色映射。
     * 使用事务感知的会话读取正式 XML，使权限查询遵循认证组件设置的搜索路径。
     */
    private AuthRoleMapper roleMapper(DataSource source) throws Exception {
        var mybatis = new MybatisConfiguration();
        mybatis.setMapUnderscoreToCamelCase(true);
        mybatis.setEnvironment(new Environment("admin-test", new SpringManagedTransactionFactory(), source));
        mybatis.getTypeAliasRegistry().registerAlias("authRole", AuthRoleEntity.class);
        String mapping = "mapper/AuthRole.xml";
        try (var input = new ClassPathResource(mapping).getInputStream()) {
            new XMLMapperBuilder(input, mybatis, mapping, mybatis.getSqlFragments()).parse();
        }
        var sessions = new SqlSessionTemplate(new MybatisSqlSessionFactoryBuilder().build(mybatis));
        return sessions.getMapper(AuthRoleMapper.class);
    }
}

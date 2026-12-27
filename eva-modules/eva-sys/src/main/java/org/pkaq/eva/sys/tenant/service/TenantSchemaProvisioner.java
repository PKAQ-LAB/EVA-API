package org.pkaq.eva.sys.tenant.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.tenant.TrustedTenantSchemaResolver;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.tenant.util.TenantCodeRules;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 由平台控制面创建可信租户 schema 并执行租户侧迁移。
 *
 * @author PKAQ
 * @date 2026-10-09
 */
@Service
@RequiredArgsConstructor
public class TenantSchemaProvisioner {
    private static final Pattern SAFE_SCHEMA = Pattern.compile("^[a-z][a-z0-9_]{0,62}$");

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // 数据库连接源
    private final DataSource dataSource;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 可信租户模式解析器
    private final TrustedTenantSchemaResolver resolver;

    /**
     * 使用平台数据库的编码和映射创建或幂等初始化租户 Schema，不接受客户端名称。
     * 按租户编码确定隔离位置并准备私有表结构。
     *
     * @param tenantId 租户主键
     */
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRED)
    public void provision(Long tenantId) {
        // 未启用租户分库时无需创建独立的租户结构
        if (!evaConfig.getTenant().isSchemaMode()) {
            return;
        }

        // 创建租户库必须指定有效业务租户编号
        if (tenantId == null || tenantId <= 0L) {
            throw new IllegalArgumentException("租户 ID 非法");
        }
        String core = evaConfig.getTenant().getCoreSchema();

        // 核心库名称必须符合安全命名约束
        if (null == core || !SAFE_SCHEMA.matcher(core).matches()) {
            throw new IllegalStateException("平台 Schema 配置非法");
        }
        String coreTable = "\"" + core + "\".SYS_TENANT";
        List<TenantMetadata> tenants = jdbcTemplate.query(
                "SELECT CODE, SCHEMA_NAME FROM " + coreTable
                        + " WHERE ID = ? AND COALESCE(DELETED, 0) = 0 AND COALESCE(FROZEN, 0) <> 1 FOR UPDATE",
                (result, rowNumber) -> new TenantMetadata(result.getString("CODE"), result.getString("SCHEMA_NAME")),
                tenantId);

        // 仅在能唯一定位租户记录时继续初始化
        if (1 != tenants.size()) {
            throw new IllegalStateException("租户不存在或已禁用");
        }
        TenantMetadata tenant = tenants.getFirst();

        // 租户编码必须满足数据库命名规则
        if (!TenantCodeRules.isValid(tenant.code())) {
            SysCodes.TENANT_CODE_INVALID.newException();
        }
        Long codeOwners = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + coreTable + " WHERE CODE = ? AND ID <> ?",
                Long.class, tenant.code(), tenantId);

        // 拒绝复用归属不明或已被其他租户占用的编码
        if (null == codeOwners || 0L != codeOwners) {
            SysCodes.TENANT_CODE_ALREADY_EXIST.newException();
        }
        String prefix = evaConfig.getTenant().getPrefix();

        // 拼接租户库名称前校验配置的前缀
        if (null == prefix || !SAFE_SCHEMA.matcher(prefix).matches()) {
            throw new IllegalStateException("租户 Schema 前缀配置非法");
        }
        // 已保存的映射始终权威，重复初始化不得凭 code 推导后改绑到另一套数据。
        String schema = null == tenant.schema() ? prefix + tenant.code() : tenant.schema();
        resolver.validate(schema);
        Long otherOwners = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + coreTable + " WHERE SCHEMA_NAME = ? AND ID <> ?",
                Long.class, schema, tenantId);
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_catalog.pg_namespace WHERE nspname = ?)", Boolean.class, schema);

        // 无法确认目标库独占归属时禁止初始化
        if (null == otherOwners || 0L != otherOwners || null == exists
                || (Boolean.TRUE.equals(exists) && !schema.equals(tenant.schema()))) {
            SysCodes.TENANT_SCHEMA_OCCUPIED.newException();
        }
        // 已绑定的 Schema 消失意味着可能丢失数据，禁止自动重建空库掩盖问题。
        if (null != tenant.schema() && !Boolean.TRUE.equals(exists)) {
            SysCodes.TENANT_SCHEMA_OCCUPIED.newException();
        }

        // 仅在目标命名空间不存在时为租户创建新库
        if (!exists) {
            // 数据库函数同样必须严格创建，禁止 IF NOT EXISTS 跨租户复用并发出现的 Schema。
            jdbcTemplate.queryForObject("SELECT \"" + core + "\".EVA_PROVISION_TENANT_SCHEMA(?)", Object.class, schema);
        }

        // 首次创建后将租户与其专属命名空间绑定
        if (null == tenant.schema()) {
            int updated = jdbcTemplate.update("UPDATE " + coreTable + " SET SCHEMA_NAME = ?"
                    + " WHERE ID = ? AND SCHEMA_NAME IS NULL AND COALESCE(DELETED, 0) = 0"
                    + " AND COALESCE(FROZEN, 0) <> 1", schema, tenantId);

            // 租户映射必须恰好更新一条记录
            if (1 != updated) {
                throw new IllegalStateException("租户 Schema 映射更新失败");
            }
        }
        executeTenantMigrations(schema);
    }

    /**
     * 执行租户初始化脚本。
     * 临时切换连接搜索路径，执行完毕后恢复原始设置。
     */
    private void executeTenantMigrations(String schema) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        String originalPath = null;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pg_catalog.set_config('search_path', ?, true)")) {
            try (PreparedStatement query = connection.prepareStatement("SELECT current_setting('search_path')");
                 ResultSet result = query.executeQuery()) {
                result.next();
                originalPath = result.getString(1);
            }
            statement.setString(1, schema);
            statement.execute();

            // 新模板直接建最终结构；既有升级账本不能被当作新模板自动修复。
            if (!hasMigration(connection, "1")) {
                try (PreparedStatement query = connection.prepareStatement("""
                        SELECT EXISTS (SELECT 1 FROM pg_catalog.pg_class
                            WHERE relnamespace=pg_catalog.to_regnamespace(pg_catalog.current_schema())
                              AND relkind IN ('r','p','v','m','S','f','c'))
                            OR EXISTS (SELECT 1 FROM pg_catalog.pg_type
                            WHERE typnamespace=pg_catalog.to_regnamespace(pg_catalog.current_schema())
                              AND typtype IN ('d','e','r','m'))
                        """); ResultSet result = query.executeQuery()) {
                    // 禁止在未登记版本的非空租户库上直接初始化
                    if (!result.next() || result.getBoolean(1)) {
                        throw new IllegalStateException("无初始化账本的非空租户结构需单独处理");
                    }
                }
                ScriptUtils.executeSqlScript(connection,
                        new ClassPathResource("db/tenant-migration/V1__TENANT_SCHEMA_BASE.sql"));
            } else {
                try (PreparedStatement query = connection.prepareStatement("""
                        SELECT NOT EXISTS (SELECT 1 FROM EVA_TENANT_SCHEMA_VERSION WHERE VERSION <> '1')
                            AND to_regclass('sys_user') IS NULL
                            AND to_regclass('sys_account') IS NOT NULL
                            AND to_regclass('sys_account_profile') IS NOT NULL
                        """); ResultSet result = query.executeQuery()) {
                    // 既有租户版本或结构不符合要求时阻止重跑初始化
                    if (!result.next() || !result.getBoolean(1)) {
                        throw new IllegalStateException("既有租户结构或版本需单独迁移，禁止重跑初始化");
                    }
                }
            }
            statement.setString(1, originalPath);
            statement.execute();
        } catch (Exception exception) {
            throw new IllegalStateException("租户 schema 初始化失败", exception);
        } finally {
            // 异常会使 PostgreSQL 事务回滚，事务级 search_path 随之恢复。
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    /**
     * 检查租户初始化资源。
     * 判断指定脚本是否存在，决定能否继续建表。
     */
    private boolean hasMigration(Connection connection, String version) throws Exception {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT to_regclass('eva_tenant_schema_version') IS NOT NULL");
             ResultSet result = query.executeQuery()) {
            result.next();

            // 缺少迁移历史表时视为尚未执行初始化
            if (!result.getBoolean(1)) {
                return false;
            }
        }
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT 1 FROM EVA_TENANT_SCHEMA_VERSION WHERE VERSION = ?")) {
            query.setString(1, version);
            try (ResultSet result = query.executeQuery()) {
                return result.next();
            }
        }
    }

    /**
     * 平台记录提供的初始化元数据，不包含客户端输入。
     */
    private record TenantMetadata(
            // 租户编码
            String code,
            // 平台解析出的租户数据库模式名称
            String schema) {
    }
}

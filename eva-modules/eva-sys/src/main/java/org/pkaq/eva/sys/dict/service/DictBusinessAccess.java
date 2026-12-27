package org.pkaq.eva.sys.dict.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchemaResolver;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.dict.cache.DictCacheHelper.Owner;
import org.pkaq.eva.sys.dict.entity.DictEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.AntPathMatcher;

/**
 * 字典可信来源、完整标签读取及真实维护资格边界。
 * @author PKAQ
 * @date 2026-11-01
 */
@Component
@RequiredArgsConstructor
class DictBusinessAccess {
    static final String SYSTEM = "SYSTEM";
    static final String BUSINESS = "BUSINESS";

    // EVA 应用配置
    private final EvaConfig config;

    // 字典数据源校验所用的数据库查询模板
    private final JdbcTemplate jdbc;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor core;

    // 可信租户模式解析器
    private final TenantSchemaResolver resolver;

    // 资源路径匹配器
    private final AntPathMatcher matcher = new AntPathMatcher();

    /**
     * 同一事务内完成一次来源核验与批量投影，不向其它读取路径提供免校验入口。
     * 核实用户及模式来源后合并系统与业务条目。
     */
    DictSnapshot snapshotProjection() {
        CurrentUser user = requireSource();
        String local = localSchema(user);
        String system = config.getTenant().isSchemaMode() ? config.getTenant().getCoreSchema() : local;
        List<Owner> owners = List.of(new Owner(system, SYSTEM), new Owner(local, BUSINESS));
        var checkedSchemas = new HashSet<String>();
        var codes = new HashSet<String>();
        Map<String, LinkedHashMap<String, String>> values = new LinkedHashMap<>();

        // 从各个可访问的字典来源组装统一快照
        for (Owner owner : owners) {
            inSource(owner, () -> {
                // 同一数据库命名空间只校验一次字典结构
                if (checkedSchemas.add(owner.schema())) {
                    requireDictionaryStructure(owner.schema());
                    Boolean incomplete = jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM SYS_DICT WHERE DELETED = 0
                              AND (CATEGORY IS NULL OR CATEGORY NOT IN ('SYSTEM', 'BUSINESS')))
                            """, Boolean.class);

                    // 字典分类完整性未经确认时终止快照发布
                    if (!Boolean.FALSE.equals(incomplete)) {
                        throw new DictSourceException();
                    }
                }
                Map<Long, LinkedHashMap<String, String>> buckets = new LinkedHashMap<>();
                jdbc.query("""
                        SELECT ID, CODE, FROZEN FROM SYS_DICT WHERE DELETED = 0 AND CATEGORY = ? ORDER BY SORT, ID
                        """, row -> {
                            String code = row.getString("code");

                            // 冻结主项亦参与编码冲突核验，空明细仍形成有效空字典。
                            if (code == null || code.isBlank() || !codes.add(code)) {
                                throw new DictSourceException();
                            }

                            // 仅为未冻结的字典建立可用明细映射
                            if (row.getInt("frozen") != 1) {
                                LinkedHashMap<String, String> items = new LinkedHashMap<>();
                                buckets.put(row.getLong("id"), items);
                                values.put(code, items);
                            }
                        }, owner.category());
                jdbc.query("""
                        SELECT item.MAIN_ID, item.D_CODE, item.D_VALUE
                        FROM SYS_DICT_ITEM item JOIN SYS_DICT main ON main.ID = item.MAIN_ID
                        WHERE main.DELETED = 0 AND main.CATEGORY = ? AND COALESCE(main.FROZEN, 0) <> 1
                          AND item.DELETED = 0 AND item.FROZEN <> 1
                        ORDER BY main.SORT, main.ID, item.SORT, item.ID
                        """, row -> {
                            Map<String, String> items = buckets.get(row.getLong("main_id"));
                            String key = row.getString("d_code");
                            String label = row.getString("d_value");

                            // 拒绝无主项、编码重复或缺少显示文字的明细
                            if (items == null || key == null || key.isBlank() || label == null
                                    || items.containsKey(key)) {
                                throw new DictSourceException();
                            }
                            items.put(key, label);
                        }, owner.category());
                return null;
            });
        }
        return DictSnapshot.create(user, owners, values);
    }

    /**
     * 普通有效主体可读标签；不得以维护资格代替有效主体核验。
     * 根据部署方式分别定位系统分类和本地业务分类。
     */
    List<Owner> sources() {
        CurrentUser user = requireSource();
        String local = localSchema(user);
        String system = config.getTenant().isSchemaMode() ? config.getTenant().getCoreSchema() : local;
        List<Owner> owners = List.of(new Owner(system, SYSTEM), new Owner(local, BUSINESS));

        // 逐一核对用户可访问的字典来源
        for (Owner owner : owners) {
            inSource(owner, () -> {
                requireDictionaryStructure(owner.schema());
                return null;
            });
        }
        return owners;
    }

    /**
     * 定位业务字典归属。
     * 从核验后的来源中取得本地业务分类。
     */
    Owner businessOwner() {
        return sources().get(1);
    }

    /**
     * 临时只使用一个schema，finally恢复调用方search_path，不改CurrentUser/TenantContext。
     * 要求处于事务中并限定数据库模式，防止错误回退。
     */
    <T> T inSource(Owner owner, Supplier<T> action) {
        // 切换字典来源必须处于有效事务内
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("字典来源读取必须位于事务内");
        }
        String previous = jdbc.queryForObject("SELECT current_setting('search_path')", String.class);
        try {
            jdbc.queryForObject("SELECT pg_catalog.set_config('search_path', ?, true)", String.class, owner.schema());
            return action.get();
        } finally {
            jdbc.queryForObject("SELECT pg_catalog.set_config('search_path', ?, true)", String.class, previous);
        }
    }

    /**
     * 完整标签清单不受个人scope裁剪，仅用于已核验来源的共享只读缓存。
     * 加载编号、编码、分类与锁定信息供完整性校验。
     */
    List<DictEntity> completeDicts(Owner owner, String code) {
        return inSource(owner, () -> jdbc.query("""
                SELECT ID, CODE, CATEGORY, FROZEN FROM SYS_DICT
                WHERE DELETED = 0 AND CATEGORY = ?
                  AND (?::varchar IS NULL OR CODE = ?) ORDER BY SORT, ID
                """, (row, index) -> {
                    DictEntity entity = new DictEntity();
                    entity.setId(row.getLong("id"));
                    entity.setCode(row.getString("code"));
                    entity.setCategory(row.getString("category"));
                    entity.setFrozen(row.getInt("frozen") == 1 ? FrozenEnumm.FROZEN : FrozenEnumm.UN_FROZEN);
                    return entity;
                }, owner.category(), code, code));
    }

    /**
     * 获取指定主项的完整明细。
     * 在正确数据源内构造有序编码映射。
     */
    LinkedHashMap<String, String> completeItems(Owner owner, Long id) {
        return inSource(owner, () -> {
            LinkedHashMap<String, String> items = new LinkedHashMap<>();
            jdbc.query("""
                    SELECT D_CODE, D_VALUE FROM SYS_DICT_ITEM
                    WHERE MAIN_ID = ? AND DELETED = 0 AND FROZEN <> 1 ORDER BY SORT, ID
                    """, row -> {
                        String key = row.getString("d_code");
                        String value = row.getString("d_value");

                        // 拒绝将无效或重复的明细写入字典快照
                        if (key == null || key.isBlank() || value == null || items.containsKey(key)) {
                            throw new DictSourceException();
                        }
                        items.put(key, value);
                    }, id);
            return items;
        });
    }

    /**
     * 资格来自实际账号和角色关系，不信任缓存角色字符串及ALL数据scope。
     * 结合部署模式、可信身份和管理员资格决定是否允许维护。
     */
    boolean businessWritable() {
        sources();
        CurrentUser user = requireSource();
        boolean schemaMode = config.getTenant().isSchemaMode();
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM SYS_ACCOUNT account
                    JOIN SYS_ROLEUSER_REF membership ON membership.USER_ID = account.ID
                    JOIN SYS_ROLE role ON role.ID = membership.ROLE_ID
                    WHERE account.ID = ? AND account.DELETED = 0 AND account.FROZEN IN (0, 9999)
                      AND role.DELETED = 0 AND role.CODE = ?
                """ + (schemaMode ? " AND role.FROZEN = 9999)"
                : " AND role.FROZEN IN (0, 9999) AND account.TENANT_ID = 0 AND role.TENANT_ID = 0)"),
                Boolean.class, user.getUserId(), schemaMode ? "TENANT_ADMIN" : "ROLE_ADMIN"));
    }

    /**
     * 维护资格始终核验，资源开关只影响操作资源校验。
     * 同时校验业务维护资格及请求方法和路径授权。
     */
    void requireWrite(String method, String path) {
        sources();

        // 当前身份无业务字典写入资格时拒绝修改
        if (!businessWritable()) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 资源权限关闭时无需继续校验接口授权
        if (!config.getResourcePermission().isEnable()) {
            return;
        }
        String[] permits = config.getAuth().getPermit();

        // 匹配免鉴权路径时跳过角色资源检查
        if (permits != null && java.util.Arrays.stream(permits).anyMatch(value -> matcher.match(value, path))) {
            return;
        }
        CurrentUser user = UserContext.currentOrNull();
        boolean schemaMode = config.getTenant().isSchemaMode();
        List<Long> ids = jdbc.queryForList("""
                SELECT DISTINCT reference.RESOURCE_ID
                FROM SYS_ROLEUSER_REF membership
                JOIN SYS_ROLE role ON role.ID = membership.ROLE_ID
                JOIN SYS_ROLERES_REF reference ON reference.ROLE_ID = role.ID
                WHERE membership.USER_ID = ? AND role.DELETED = 0 AND role.FROZEN IN (0, 9999)
                """ + (schemaMode ? "" : " AND role.TENANT_ID = 0"), Long.class, user.getUserId());

        // 缺少有效的角色编号时拒绝字典写入
        if (ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id <= 0L)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        String idList = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        Owner owner = sources().getFirst();
        List<Map<String, Object>> grants = inSource(owner, () -> {
            requireTables(owner.schema(), "sys_module_resources", "sys_module");

            // 分库模式先核实授权表归属，避免回退到核心库
            if (schemaMode) {
                requireTables(owner.schema(), "sys_tenant_resource");
            }
            return jdbc.queryForList("""
                    SELECT r.RESOURCE_URL, r.RESOURCE_TYPE
                    FROM SYS_MODULE_RESOURCES r JOIN SYS_MODULE module ON module.ID = r.MAIN_ID
                    WHERE r.DELETED = 0 AND module.DELETED = 0 AND module.FROZEN IN (0, 9999)
                      AND COALESCE(r.TENANT_ID, 0) = 0 AND COALESCE(module.TENANT_ID, 0) = 0
                    """ + " AND r.ID IN (" + idList + ")"
                    + (schemaMode ? " AND EXISTS (SELECT 1 FROM SYS_TENANT_RESOURCE ceiling"
                    + " WHERE ceiling.RESOURCE_ID = r.ID AND ceiling.TENANT_ID = ?)" : ""),
                    schemaMode ? new Object[]{user.getTenantId()} : new Object[0]);
        });
        boolean allowed = grants.stream().anyMatch(row -> row.get("resource_url") instanceof String url
                && row.get("resource_type") instanceof String type
                && ("*".equals(type.trim()) || method.equalsIgnoreCase(type.trim()))
                && matchesPath(type.trim(), url.trim(), path));

        // 未获得当前字典操作权限时拒绝写入
        if (!allowed) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 匹配字典维护接口。
     * 兼容路径模板和实际带编号的请求地址。
     */
    private boolean matchesPath(String method, String pattern, String path) {
        // 先尝试按完整路径模式匹配授权
        if (matcher.match(pattern, path)) {
            return true;
        }
        String normalized = pattern.endsWith("/") ? pattern.substring(0, pattern.length() - 1) : pattern;
        return "*".equals(method) && !"/".equals(pattern) && path.startsWith(normalized + "/");
    }

    /**
     * 每个实际来源都拒绝未分类有效行，不能被个人scope掩盖。
     * 逐来源检查未分类或分类异常数据，阻止含糊读写。
     */
    void requireClassifiedList() {
        // 逐一检查可访问来源中的字典分类完整性
        for (Owner owner : sources()) {
            inSource(owner, () -> {
                Boolean incomplete = jdbc.queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM SYS_DICT WHERE DELETED = 0
                          AND (CATEGORY IS NULL OR CATEGORY NOT IN ('SYSTEM', 'BUSINESS')))
                        """, Boolean.class);

                // 无法确认字典全部完成分类时停止列表读取
                if (!Boolean.FALSE.equals(incomplete)) {
                    throw new DictSourceException();
                }
                return null;
            });
        }
    }

    /**
     * 校验分类参数。
     * 只接受已约定的系统字典和业务字典分类。
     */
    void validateCategory(String category) {
        // 仅允许查询系统字典或业务字典
        if (category != null && !SYSTEM.equals(category) && !BUSINESS.equals(category)) {
            CommonCodes.PARAM_ERROR.newException();
        }
    }

    /**
     * 确认是可维护的业务分类。
     * 拒绝对系统分类执行变更。
     */
    void requireBusiness(DictEntity entity) {
        // 仅业务分类允许通过维护入口写入
        if (!BUSINESS.equals(entity.getCategory())) {
            CommonCodes.PERMISSION_DENY.newException();
        }
    }

    /**
     * 判定主项只读状态。
     * 综合维护资格、所属分类及内置锁定状态。
     */
    boolean readOnly(DictEntity entity, boolean writable) {
        return !writable || !BUSINESS.equals(entity.getCategory()) || entity.getFrozen() == FrozenEnumm.READ_ONLY;
    }

    /**
     * 系统保留码不能由个人scope隐藏，也不能与另一来源合并覆盖。
     * 逐个检查当前可见来源并排除正在编辑的主项。
     */
    boolean codeExists(Long id, String code) {
        // 跨可读来源检查字典编码是否已被使用
        for (Owner owner : sources()) {
            Boolean exists = inSource(owner, () -> jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM SYS_DICT WHERE DELETED = 0 AND CATEGORY = ? AND CODE = ?
                      AND (?::bigint IS NULL OR CATEGORY = 'SYSTEM' OR ID <> ?))
                    """, Boolean.class, owner.category(), code, id, id));

            // 发现任一来源已使用该编码时停止查找
            if (Boolean.TRUE.equals(exists)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 拒绝字典编码冲突。
     * 存在同编码主项时返回明确的重复提示。
     */
    void ensureCodeAvailable(Long id, String code) {
        // 字典编码与已有记录冲突时阻止保存
        if (codeExists(id, code)) {
            SysCodes.DICT_CODE_EXISTS.newException();
        }
    }

    /**
     * 确认访问字典的身份来源。
     * 要求请求用户和租户上下文可信且一致。
     */
    private CurrentUser requireSource() {
        CurrentUser user = UserContext.currentOrNull();

        // 字典来源校验要求有效用户和活动事务
        if (user == null || user.getUserId() <= 0L
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || jdbc.getDataSource() == null
                || !(TransactionSynchronizationManager.getResource(jdbc.getDataSource())
                instanceof ConnectionHolder holder) || holder.getConnection() == null) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        String schema = localSchema(user);

        // 拒绝当前租户上下文与字典归属不一致的请求
        if ((TenantContext.tenantId() != null || TenantContext.schemaName() != null)
                && (!Objects.equals(user.getTenantId(), TenantContext.tenantId())
                || !schema.equals(TenantContext.schemaName()))) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 连接实际所在库不符时禁止读取字典
        if (!schema.equals(jdbc.queryForObject("SELECT current_schema()", String.class))) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        requireTables(schema, "sys_dict", "sys_dict_item", "sys_account", "sys_role",
                "sys_roleuser_ref", "sys_roleres_ref", "sys_account_profile", "sys_organization");
        String tenantClause = config.getTenant().isSchemaMode() ? "" : " AND TENANT_ID = 0";
        Boolean active = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM SYS_ACCOUNT WHERE ID = ?"
                + " AND DELETED = 0 AND FROZEN IN (0, 9999)" + tenantClause + ")",
                Boolean.class, user.getUserId());

        // 账号有效性无法确认时拒绝访问字典
        if (!Boolean.TRUE.equals(active)) {
            CommonCodes.PERMISSION_DENY.newException();
        }
        return user;
    }

    /**
     * 确定本地业务数据位置。
     * 按部署模式及当前租户选取合法的数据库模式。
     */
    private String localSchema(CurrentUser user) {
        String schema;

        // 单体零租户直接使用配置的业务库
        if (config.isStandaloneMode() && !config.getTenant().isEnable() && user.getTenantId() == 0L) {
            schema = config.getTenant().getStandaloneSchema();
        }
        // 分库部署从核心库解析可信租户归属
        else if ((config.isSaasMode() || config.isPlatformMode())
                && config.getTenant().isSchemaMode() && user.getTenantId() > 0L) {
            schema = core.execute(template -> {
                requireTables(config.getTenant().getCoreSchema(), "sys_tenant");
                return resolver.resolve(user.getTenantId());
            });
        } else {
            throw new DictSourceException();
        }

        // 无法解析合法字典库名时中止访问
        if (schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            throw new DictSourceException();
        }
        return schema;
    }

    /**
     * 核实目标模式具备所需表。
     * 检查模式标识和表的实际归属，防止回退读取其他来源。
     */
    private void requireTables(String schema, String... tables) {
        // 无法解析合法字典库名时中止访问
        if (schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            throw new DictSourceException();
        }

        // 逐表核验字典操作涉及的物理来源
        for (String table : tables) {
            String namespace = jdbc.queryForObject("""
                    SELECT (SELECT n.nspname FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n
                    ON n.oid = c.relnamespace WHERE c.oid = pg_catalog.to_regclass(?))
                    """, String.class, table);

            // 拒绝回退到其他命名空间的同名数据表
            if (!schema.equals(namespace)) {
                throw new DictSourceException();
            }
        }
    }

    /**
     * 核实字典存储结构。
     * 检查主表、明细表以及隔离查询必需的字段。
     */
    private void requireDictionaryStructure(String schema) {
        requireTables(schema, "sys_dict", "sys_dict_item");

        // 分别核对字典主表与明细表的必要字段
        for (String table : List.of("sys_dict", "sys_dict_item")) {
            List<String> expected = new ArrayList<>(List.of("id", "revision", "deleted", "frozen", "sort",
                    "create_id", "create_by", "utc_create", "modify_id", "modify_by", "utc_modify", "remark"));
            expected.addAll("sys_dict".equals(table) ? List.of("type", "code", "name", "category")
                    : List.of("main_id", "d_code", "d_value"));
            List<String> columns = jdbc.queryForList("""
                    SELECT column_name FROM information_schema.columns WHERE table_schema = ? AND table_name = ?
                    """, String.class, schema, table);

            // 字典表缺失必要列时停止读取
            if (!columns.containsAll(expected)) {
                throw new DictSourceException();
            }
        }
        Boolean category = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema = ? AND table_name = 'sys_dict' AND column_name = 'category'
                  AND data_type = 'character varying' AND character_maximum_length = 16)
                """, Boolean.class, schema);
        List<String> definitions = jdbc.queryForList("""
                SELECT pg_catalog.pg_get_constraintdef(oid) FROM pg_catalog.pg_constraint
                WHERE conrelid = pg_catalog.to_regclass('sys_dict')
                  AND conname = 'ck_sys_dict_category' AND contype = 'c' AND convalidated
                """, String.class);
        String definition = definitions.size() == 1 ? definitions.getFirst()
                .replaceAll("::(?:character varying|text)(?:\\[\\])?", "")
                .replaceAll("[\\s()]", "") : "";

        // 字典分类列或约束不符合约定时拒绝生成快照
        if (!Boolean.TRUE.equals(category)
                || !"CHECKcategoryISNULLORcategory=ANYARRAY['SYSTEM','BUSINESS']".equals(definition)) {
            throw new DictSourceException();
        }
    }
}

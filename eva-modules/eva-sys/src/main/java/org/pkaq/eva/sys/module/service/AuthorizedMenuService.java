package org.pkaq.eva.sys.module.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchemaRouter;
import org.pkaq.eva.sys.module.ModuleActionKey;
import org.pkaq.eva.sys.module.mapper.AuthorizedMenuMapper;
import org.pkaq.eva.sys.module.mapper.AuthorizedMenuRow;
import org.pkaq.eva.sys.module.vo.ModuleMenuVo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 当前认证用户的菜单元数据边界，不改变业务查询的数据范围。
 * @author PKAQ
 * @date 2026-10-28
 */
@Service
@RequiredArgsConstructor
public class AuthorizedMenuService {
    // 当前身份可访问的菜单与资源查询接口
    private final AuthorizedMenuMapper mapper;

    // EVA 应用配置
    private final EvaConfig config;

    // 租户数据库模式路由器
    private final TenantSchemaRouter router;

    // 平台核心数据库模式执行器
    private final CoreSchemaExecutor coreExecutor;

    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    /**
     * 从认证上下文取得身份，并仅返回有效授权资源对应的菜单。
     * 核验访问来源后加载有效权限并构建导航树。
     * @return 当前用户菜单树
     */
    @Transactional(readOnly = true)
    public Collection<ModuleMenuVo> fetchCurrentMenus() {
        CurrentUser user = UserContext.currentOrNull();

        // 加载菜单前确认存在有效登录身份和事务
        if (null == user || user.getUserId() <= 0L
                || !TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new SecurityException("菜单读取缺少可信身份或只读事务");
        }
        Long previousTenant = TenantContext.tenantId();
        String previousSchema = TenantContext.schemaName();

        // 拒绝与登录身份不符的外部租户路由
        if ((null != previousTenant || null != previousSchema)
                && (!Objects.equals(previousTenant, user.getTenantId()) || null == previousSchema)) {
            throw new SecurityException("菜单租户上下文冲突");
        }

        // 未分库时按单体规则核验菜单来源
        if (!config.getTenant().isSchemaMode()) {
            requireStandaloneSource(user, previousSchema);
            return loadMenus(user, false);
        }

        // 分库菜单查询必须具有有效业务租户身份
        if (user.getTenantId() <= 0L) {
            throw new SecurityException("菜单读取缺少可信租户");
        }
        String previousPath = null;
        try {
            previousPath = router.routeCurrentTransaction(user.getTenantId());

            // 切换后再次核实租户与数据库上下文
            if (!Objects.equals(TenantContext.tenantId(), user.getTenantId())
                    || null == TenantContext.schemaName()
                    || (null != previousSchema && !previousSchema.equals(TenantContext.schemaName()))) {
                throw new SecurityException("菜单租户路由不一致");
            }
            requireTableSources(TenantContext.schemaName(),
                    List.of("sys_roleuser_ref", "sys_role", "sys_roleres_ref"));
            return loadMenus(user, true);
        } finally {
            try {
                // 查询结束后恢复连接原有搜索路径
                if (null != previousPath) {
                    router.restoreCurrentTransaction(previousPath);
                }
            } finally {
                // 进入前没有租户上下文时清除临时路由
                if (null == previousTenant && null == previousSchema) {
                    TenantContext.clear();
                } else {
                    TenantContext.bind(previousTenant, previousSchema);
                }
            }
        }
    }

    /**
     * 读取授权菜单行。
     * 取得当前有效资源，再按授权范围加载菜单配置。
     */
    private Collection<ModuleMenuVo> loadMenus(CurrentUser user, boolean schemaMode) {
        Set<Long> resourceIds = mapper.selectCurrentResourceIds(user.getUserId(), !schemaMode);

        // 当前身份没有资源授权时返回空菜单
        if (null == resourceIds || resourceIds.isEmpty()) {
            return List.of();
        }

        // 拒绝将无效资源编号用于菜单授权
        if (resourceIds.stream().anyMatch(resourceId -> null == resourceId || resourceId <= 0L)) {
            throw new SecurityException("菜单授权资源编号非法");
        }
        List<AuthorizedMenuRow> rows = schemaMode
                ? coreExecutor.execute(template -> mapper.selectMenuRows(resourceIds, user.getTenantId(), true))
                : mapper.selectMenuRows(resourceIds, 0L, false);
        return buildTree(rows);
    }

    /**
     * 确认单体菜单来源。
     * 校验单体模式使用的数据库范围。
     */
    private void requireStandaloneSource(CurrentUser user, String previousSchema) {
        String schema = config.getTenant().getStandaloneSchema();

        // 单体菜单仅允许在禁用租户隔离的零租户下读取
        if (!config.isStandaloneMode() || config.getTenant().isEnable() || 0L != user.getTenantId()
                || null == schema || !schema.matches("[a-z_][a-z0-9_]{0,62}")
                || (null != previousSchema && !schema.equals(previousSchema))
                || null == jdbcTemplate.getDataSource()
                || !TransactionSynchronizationManager.hasResource(jdbcTemplate.getDataSource())) {
            throw new SecurityException("独立菜单数据源边界非法");
        }
        String currentSchema = jdbcTemplate.queryForObject("SELECT current_schema()", String.class);

        // 数据库连接必须指向配置的单体业务库
        if (!schema.equals(currentSchema)) {
            throw new SecurityException("独立菜单 schema 不一致");
        }
        // 核对实际解析来源，禁止 search_path 从其它 schema 补齐授权表。
        requireTableSources(schema, List.of("sys_roleuser_ref", "sys_role", "sys_roleres_ref",
                "sys_module", "sys_module_resources"));
    }

    /**
     * 核验菜单与授权表归属。
     * 防止搜索路径退回到其他模式的同名表。
     */
    private void requireTableSources(String schema, List<String> tables) {
        // 逐项核查构建授权菜单所需的数据表来源
        for (String table : tables) {
            String namespace = jdbcTemplate.queryForObject("""
                    SELECT n.nspname FROM pg_catalog.pg_class c
                    JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                    WHERE c.oid = pg_catalog.to_regclass(?)
                    """, String.class, table);

            // 拒绝从其他库回退读取同名授权表
            if (!schema.equals(namespace)) {
                throw new SecurityException("独立菜单授权表来源不一致");
            }
        }
    }

    /**
     * 组装前端菜单层级。
     * 挂接父子节点并把有效动作键归入所属菜单。
     */
    private Collection<ModuleMenuVo> buildTree(List<AuthorizedMenuRow> rows) {
        Map<Long, ModuleMenuVo> modules = new LinkedHashMap<>();
        Map<Long, Set<Long>> resourceKeys = new LinkedHashMap<>();

        // 按模块归并已授权的菜单资源行
        for (AuthorizedMenuRow row : rows) {
            ModuleMenuVo module = row.getModule();

            // 模块或资源标识不完整时拒绝构造授权树
            if (null == module || null == module.getId() || null == row.getResource()
                    || null == row.getResource().getId()) {
                throw new SecurityException("菜单授权投影不完整");
            }
            ModuleMenuVo target = modules.computeIfAbsent(module.getId(), moduleId -> {
                module.setResources(new ArrayList<>());
                module.setChildren(null);
                return module;
            });

            // 同一模块只处理一次相同资源
            if (resourceKeys.computeIfAbsent(module.getId(), moduleId -> new HashSet<>())
                    .add(row.getResource().getId())) {
                String actionKey = ModuleActionKey.normalize(row.getResource().getActionKey());

                // 仅将有效且未出现的操作键加入菜单
                if (actionKey != null && !target.getResources().contains(actionKey)) {
                    target.getResources().add(actionKey);
                }
            }
        }
        List<ModuleMenuVo> roots = new ArrayList<>();

        // 逐个确定模块的父级以及在菜单树中的位置
        for (ModuleMenuVo module : modules.values()) {
            Set<Long> ancestors = new HashSet<>();
            ModuleMenuVo current = module;

            // 沿父级链向上核验菜单层级
            while (null != current) {
                // 遇到重复祖先时拒绝构建循环菜单
                if (!ancestors.add(current.getId())) {
                    throw new SecurityException("菜单父子关联存在循环");
                }
                current = modules.get(current.getPid());
            }
            ModuleMenuVo parent = modules.get(module.getPid());

            // 可见范围内没有父级的模块作为根节点
            if (null == parent) {
                roots.add(module);
            } else {
                // 首次挂载子菜单时初始化父节点的子项集合
                if (null == parent.getChildren()) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(module);
            }
        }
        return roots;
    }
}

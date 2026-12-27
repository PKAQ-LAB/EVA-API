package org.pkaq.eva.auth.adapter.role.service;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.access.tenant.TenantContext;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 岗位资格只查询当前认证来源，显式schema防止同名表回落。
 * @author PKAQ
 * @date 2026-11-01
 */
@Component
@RequiredArgsConstructor
public class MybatisPostEligibilityQuery {
    // 数据库查询模板
    private final JdbcTemplate jdbcTemplate;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 同一查询核有效账号、角色、角色成员、岗位成员及配置，不查询业务记录作者。
     * 将角色配置与用户有效岗位关系比对，找出符合条件的范围。
     */
    public Map<Long, List<Long>> find(Long userId) {
        String schema;

        // 租户隔离模式从当前路由获取岗位所属库
        if (evaConfig.getTenant().isSchemaMode()) {
            schema = TenantContext.schemaName();

            // 缺少业务租户身份时不给予岗位数据范围
            if (TenantContext.tenantId() == null || TenantContext.tenantId() <= 0L) {
                return Map.of();
            }
        }
        // 单体模式使用配置的业务库查询岗位
        else if (evaConfig.isStandaloneMode() && !evaConfig.getTenant().isEnable()) {
            schema = evaConfig.getTenant().getStandaloneSchema();
        } else {
            return Map.of();
        }

        // 用户或库名无法核实时返回空岗位权限
        if (userId == null || userId <= 0L || schema == null || !schema.matches("[a-z_][a-z0-9_]{0,62}")) {
            return Map.of();
        }
        String prefix = "\"" + schema + "\".";
        String sql = "SELECT r.id,r.data_post_ids,p.id AS post_id FROM " + prefix + "sys_role r JOIN "
                + prefix + "sys_roleuser_ref ru ON ru.role_id=r.id JOIN " + prefix
                + "sys_account a ON a.id=ru.user_id JOIN " + prefix
                + "sys_postuser_ref pu ON pu.user_id=a.id JOIN " + prefix + "sys_post p ON p.id=pu.post_id"
                + " WHERE a.id=? AND a.deleted=0 AND a.frozen IN (0,9999)"
                + " AND r.data_scope='0006' AND r.deleted=0 AND r.frozen IN (0,9999)"
                + " AND p.deleted=0 AND p.frozen IN (0,9999)"
                + (evaConfig.getTenant().isSchemaMode() ? "" : " AND (a.tenant_id IS NULL OR a.tenant_id=0)"
                    + " AND (r.tenant_id IS NULL OR r.tenant_id=0) AND (p.tenant_id IS NULL OR p.tenant_id=0)"
                    + " AND (pu.tenant_id IS NULL OR pu.tenant_id=0)");
        return jdbcTemplate.execute((ConnectionCallback<Map<Long, List<Long>>>) connection -> {
            try (var current = connection.prepareStatement("SELECT current_schema()");
                 var source = current.executeQuery()) {
                // 连接实际所在库不符时拒绝读取岗位
                if (!source.next() || !schema.equals(source.getString(1))) {
                    return Map.of();
                }
            }
            Map<Long, List<Long>> configured = new HashMap<>();
            Set<Long> effective = new HashSet<>();
            try (var query = connection.prepareStatement(sql)) {
                query.setLong(1, userId);
                try (var rows = query.executeQuery()) {
                    // 汇总各角色与用户岗位的匹配结果
                    while (rows.next()) {
                        configured.put(rows.getLong("id"), parse(rows.getString("data_post_ids")));
                        effective.add(rows.getLong("post_id"));
                    }
                }
            }
            configured.entrySet().removeIf(entry -> entry.getValue().stream().noneMatch(effective::contains));
            return Map.copyOf(configured);
        });
    }

    /**
     * 非规范或不完整历史集合整体失效，禁止删掉坏ID后继续放行。
     * 拆分持久化的岗位编号集合，排除不合法的输入。
     */
    private List<Long> parse(String csv) {
        // 岗位列表只能包含逗号分隔的正整数编号
        if (csv == null || !csv.matches("[1-9][0-9]*(,[1-9][0-9]*)*")) {
            return List.of();
        }
        try {
            List<Long> ids = Arrays.stream(csv.split(",")).map(Long::valueOf).toList();
            return ids.stream().distinct().count() == ids.size() ? ids : List.of();
        } catch (NumberFormatException exception) {
            return List.of();
        }
    }
}

package org.pkaq.core.mybatis.tenant;

/**
 * 根据服务端租户 ID 解析可信 schema。
 *
 * @author PKAQ
 */
public interface TenantSchemaResolver {
    /**
     * 解析可信的租户库名。
     * 依据已确认的租户标识选择数据库模式，避免使用请求拼接库名。
     */
    String resolve(Long tenantId);
}

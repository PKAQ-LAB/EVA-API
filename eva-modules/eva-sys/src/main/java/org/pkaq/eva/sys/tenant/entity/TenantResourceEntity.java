package org.pkaq.eva.sys.tenant.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.Alias;

/**
 * 租户授权资源关系。
 *
 * @author PKAQ
 */
@Data
@Alias("tenantResource")
@TableName("SYS_TENANT_RESOURCE")
public class TenantResourceEntity {
    // 数据所属租户 ID
    private Long tenantId;

    // 授权资源 ID
    private Long resourceId;
}

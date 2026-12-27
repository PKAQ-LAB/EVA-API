package org.pkaq.eva.sys.tenant.pkg.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.Alias;

/**
 * 租户套餐授权资源关系。
 *
 * @author PKAQ
 */
@Data
@Alias("tenantPackageResource")
@TableName("SYS_TENANT_PACKAGE_RESOURCE")
public class TenantPackageResourceEntity {
    // 租户套餐 ID
    private Long packageId;

    // 授权资源 ID
    private Long resourceId;
}

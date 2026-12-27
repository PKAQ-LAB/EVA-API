package org.pkaq.eva.sys.tenant.pkg.entity;

import com.baomidou.mybatisplus.annotation.SqlCondition;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.eva.mybatis.mvc.entity.StdEntity;

/**
 * 租户套餐实体。
 *
 * @author PKAQ
 */
@Data
@Alias("tenantPackageEntity")
@TableName("SYS_TENANT_PACKAGE")
@EqualsAndHashCode(callSuper = true)
public class TenantPackageEntity extends StdEntity {

    // 租户套餐编码
    @TableField(condition = SqlCondition.LIKE)
    private String code;

    // 租户套餐名称
    @TableField(condition = SqlCondition.LIKE)
    private String name;

    // 许可的用户数上限
    private int authUserCount;

    // 套餐授权有效天数
    private int validDays;
}

package org.pkaq.eva.sys.tenant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 租户获得的平台角色模板授权。
 *
 * @author PKAQ
 */
@Data
@Alias("tenantUser")
@TableName("SYS_TENANT_ROLE")
@EqualsAndHashCode()
public class TenantRoleEntity {
    // 租户角色授权记录 ID
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    // 数据所属租户 ID
    @NotNull
    private Long tenantId;

    // 分配给租户的角色模板 ID
    @NotNull
    private Long roleId;

    // 授权是否有效
    private Boolean active;

    // 授予权限的时间
    private LocalDateTime grantedAt;

    // 撤销授权的时间
    private LocalDateTime revokedAt;

    // 授权状态变更原因
    private String statusReason;
}

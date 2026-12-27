package org.pkaq.eva.sys.role.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 角色用户关系表
 *
 * @author PKAQ
 */
@Data
@Alias("roleUser")
@TableName("SYS_ROLEUSER_REF")
@EqualsAndHashCode()
public class RoleUserEntity {
    // 分配给用户的角色 ID
    private Long roleId;

    // 用户账号 ID
    private Long userId;
}

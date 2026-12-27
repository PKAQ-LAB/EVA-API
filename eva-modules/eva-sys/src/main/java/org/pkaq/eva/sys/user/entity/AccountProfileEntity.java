package org.pkaq.eva.sys.user.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.Alias;
import org.pkaq.eva.core.mvc.entity.Entity;

/**
 * 管理端可选档案，共享账号标识，不重复凭据和审计字段。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Data
@Alias("accountProfile")
@TableName("SYS_ACCOUNT_PROFILE")
public class AccountProfileEntity implements Entity {
    // 关联的账号 ID
    @TableId(value = "ACCOUNT_ID", type = IdType.INPUT)
    private Long accountId;

    // 用户档案编码
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String code;

    // 用户档案姓名
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String name;

    // 所属部门 ID
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long deptId;

    /**
     * 档案与账号共享同一主键。
     * 将关联账号编号作为档案的唯一标识。
     */
    @Override
    public Long getId() {
        return accountId;
    }
}

package org.pkaq.eva.sys.post.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.apache.ibatis.type.JdbcType;
import org.pkaq.eva.core.mvc.entity.Entity;

/**
 * 岗位-用户 关系表
 * <p>
 * 字段约定：
 * - id：独立主键（避免 (postId, userId) 复合主键带来的 Mapper 操作复杂度）
 * - 租户隔离由 schema 路由保证，关系表不得保存 tenantId
 * - 审计字段：记录授权人 / 授权时间（便于追溯）
 * - DB 层需要补 UNIQUE(post_id, user_id) 约束防止重复授权
 *
 * @author PKAQ
 */
@Data
@Alias("postUser")
@TableName("SYS_POSTUSER_REF")
@EqualsAndHashCode(callSuper = false)
public class PostUserEntity implements Entity {
    // 记录主键
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    // 关联的岗位 ID
    @NotNull
    private Long postId;

    // 用户账号 ID
    @NotNull
    private Long userId;

    // 授权人 ID
    @TableField(fill = FieldFill.INSERT)
    private Long createId;

    // 授权人
    @TableField(fill = FieldFill.INSERT, jdbcType = JdbcType.VARCHAR)
    private String createBy;

    // 授权时间
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime utcCreate;
}

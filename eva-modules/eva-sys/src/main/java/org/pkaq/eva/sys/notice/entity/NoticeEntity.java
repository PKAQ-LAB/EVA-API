package org.pkaq.eva.sys.notice.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.eva.mybatis.mvc.entity.StdEntity;

/**
 * 通知实体。 @author PKAQ。
 */
@Data
@Alias("noticeEntity")
@TableName("SYS_NOTICE")
@EqualsAndHashCode(callSuper = true)
public class NoticeEntity extends StdEntity {
    // 数据所属租户 ID
    @TableField(exist = false)
    private Long tenantId;

    // 通知标题
    private String title;

    // 通知正文
    private String content;

    // 通知类别
    private String type;

    // 头像地址
    private String avatar;

    // 通知时间
    private LocalDateTime datetime;
}

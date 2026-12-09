package org.pkaq.sys.notice.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.core.mvc.vo.StdVo;

import java.time.LocalDateTime;

/**
 * 通知视图对象。 @author PKAQ。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeVo extends StdVo {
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

package org.pkaq.eva.sys.notice.bo;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.StdBo;

/**
 * 通知新增编辑参数。 @author PKAQ。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeAoeBo extends StdBo {
    // 通知标题
    @NotBlank
    private String title;

    // 通知正文
    private String content;

    // 通知类别
    @NotBlank
    private String type;

    // 头像地址
    private String avatar;

    // 通知时间
    private LocalDateTime datetime;
}

package org.pkaq.eva.sys.notice.bo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.PageBo;

/**
 * 通知查询参数。 @author PKAQ。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeQueryBo extends PageBo {
    // 通知标题
    private String title;

    // 通知类别
    private String type;
}

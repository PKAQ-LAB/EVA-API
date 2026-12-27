package org.pkaq.eva.sys.user.vo;

import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 当前操作者可读取的已授角色摘要，不代表有效权限。
 * @author PKAQ
 * @date 2026-10-24
 */
@Data
public class AssignedRoleSummaryVo implements Vo {
    // 角色 ID
    private Long id;

    // 角色名称
    private String name;

    // 角色编码
    private String code;

    // 冻结或只读状态
    private Integer frozen;
}

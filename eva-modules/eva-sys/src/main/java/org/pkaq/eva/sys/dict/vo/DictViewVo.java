package org.pkaq.eva.sys.dict.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 字典视图对象
 *
 * @author PKAQ
 */
@Data
public class DictViewVo implements Vo {
    @Schema(description = "字典 ID")
    private Long id;

    @Schema(description = "字典类型编码")
    private String type;

    @Schema(description = "字典编码")
    private String code;

    @Schema(description = "字典名称")
    private String name;

    @Schema(description = "备注")
    private String remark;

    // 字典所属的系统或业务分类
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
    private String category;

    // 当前身份是否只能读取该字典
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
    private boolean readOnly;

    @Schema(description = "是否锁定：0-正常，1-已锁定，9999-只读")
    private Integer frozen;

    @Schema(description = "展示顺序")
    private double sort;

    @Schema(description = "字典明细")
    private List<DictLineVo> lines = new ArrayList<>();
}

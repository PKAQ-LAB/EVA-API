package org.pkaq.eva.core.mvc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 树形结构实体基类
 *
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class StdTreeVo extends StdVo {

    @Schema(description = "编码")
    private String code;

    @Schema(description = "鑺傜偣鍚嶇О")
    private String name;

    @Schema(description = "上级节点id")
    private Long pid;

    @Schema(description = "璺緞")
    private String path;

    @Schema(description = "是否叶子")
    private Boolean isleaf;

    @Schema(description = "鏄惁閫変腑")
    private boolean checked = false;

    @Schema(description = "子节点")
    private List<StdTreeVo> children;

    /**
     * 读取键。
     * 使用节点主键作为树中稳定的标识。
     */
    public Long getKey() {
        return this.getId();
    }

    /**
     * 读取精确值。
     * 返回节点的叶子标记，供树结构匹配使用。
     */
    public Boolean getExact() {
        return this.isleaf;
    }

    /**
     * 读取子节点。
     * 无子项时返回空值，避免客户端把叶节点识别为分组。
     */
    public List<StdTreeVo> getChildren() {
        return children == null || children.isEmpty() ? null : children;
    }

    /**
     * 读取原始子节点。
     * 保留子节点集合原值，供组装树时直接操作。
     */
    public List<StdTreeVo> getOriginChildren() {
        return children;
    }
}

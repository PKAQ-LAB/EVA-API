package org.pkaq.eva.mybatis.mvc.entity;

import com.baomidou.mybatisplus.annotation.SqlCondition;
import com.baomidou.mybatisplus.annotation.TableField;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.entity.Entity;
import org.springframework.util.StringUtils;

/**
 * 树形结构实体基类
 *
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class TreeEntity implements Entity {
    @Schema(description = "id")
    private Long id;

    @TableField(condition = SqlCondition.LIKE)
    @Schema(description = "编码")
    private String code;

    @Schema(description = "是否可用")
    private String status;

    @Schema(description = "鑺傜偣鍚嶇О")
    private String name;

    @Schema(description = "上级节点id")
    private String parentId;

    @Schema(description = "上级节点名称")
    private String parentName;

    @Schema(description = "排序")
    private long orders;

    @Schema(description = "璺緞")
    private String path;

    @Schema(description = "上级节点 id 路径")
    private String pathId;

    @Schema(description = "上级节点名称路径")
    private String pathName;

    @Schema(description = "是否叶子")
    private Boolean isleaf;

    @TableField(exist = false)
    @Schema(description = "子节点")
    private List<TreeEntity> children;

    @Schema(description = "key")
    @TableField(exist = false)
    private String key;

    @Schema(description = "exact")
    @TableField(exist = false)
    private Boolean exact;

    @TableField(exist = false)
    @Schema(description = "鍥介檯鍖栭潰鍖呭睉")
    private String locale;

    /**
     * 生成菜单的国际化资源键。
     * 将路径分隔符替换为点并添加 menu 前缀，路径为空时返回空串。
     */
    public String getLocale() {
        return StringUtils.hasText(this.path) ? "menu" + this.path.replaceAll("/", ".") : "";
    }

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
    public List<TreeEntity> getChildren() {
        return children == null || children.size() < 1 ? null : children;
    }

    /**
     * 读取原始子节点。
     * 保留子节点集合原值，供组装树时直接操作。
     */
    public List<TreeEntity> getOriginChildren() {
        return children;
    }
}

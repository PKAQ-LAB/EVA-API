package org.pkaq.eva.sys.module.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 接收模块维护时提交的资源配置。
 * @author PKAQ
 */
@Data
@Schema(title = "模块资源管理")
@EqualsAndHashCode(callSuper = false)
public class ModuleResourcesBo implements Vo {

    // 模块资源 ID
    private Long id;

    @Schema(description = "模块id")
    private Long mainId;

    @Schema(description = "资源编码")
    private String code;

    @Schema(description = "前端操作key，可空；read仅表示详情")
    private String actionKey;

    // 请求是否显式提交了按钮权限键
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean actionKeySubmitted;

    /**
     * 区分旧客户端省略与显式清空操作key。
     * 按模块资源键规则整理传入值。
     */
    public void setActionKey(String actionKey) {
        this.actionKey = actionKey;
        this.actionKeySubmitted = true;
    }

    @Schema(description = "资源描述")
    private String resourceDesc;

    @Schema(description = "资源路径")
    private String resourceUrl;

    @Schema(description = "资源类型（按钮、操作）")
    private String resourceType;

    @Schema(description = "排序")
    private Double sort;
}

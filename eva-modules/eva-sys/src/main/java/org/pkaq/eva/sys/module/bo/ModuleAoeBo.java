package org.pkaq.eva.sys.module.bo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.pkaq.eva.core.mvc.bo.StdTreeBo;

/**
 * 模块管理
 *
 * @author : PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(title = "模块管理詳情Bo")
public class ModuleAoeBo extends StdTreeBo {

    @Schema(description = "模块图标")
    private String icon;

    @Schema(description = "模块路由 URL")
    private String routeUrl;

    @Schema(description = "模块前端组件 URL")
    private String componentUrl;

    @Schema(description = "模块拥有的资源")
    private List<ModuleResourcesBo> resources;

}

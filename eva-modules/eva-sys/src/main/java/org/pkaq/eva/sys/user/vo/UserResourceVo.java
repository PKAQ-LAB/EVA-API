package org.pkaq.eva.sys.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.sys.module.vo.ModuleResourcesVo;

/**
 * 表示当前用户可访问的菜单及相关资源。
 * @author : PKAQ
 */
@Data
@Schema(title = "用户拥有的模块")
public class UserResourceVo implements Vo {

    // 菜单模块 ID
    private Long id;

    // 上级节点 ID
    private Long pid;

    @Schema(description = "模块路由 URL")
    private String routeurl;

    @Schema(description = "模块前端组件 URL")
    private String modelurl;

    @Schema(description = "子节点")
    private List<UserResourceVo> children;

    @Schema(description = "模块拥有的资源")
    private List<ModuleResourcesVo> resources;

}

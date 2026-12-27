package org.pkaq.eva.sys.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Collection;
import java.util.Set;
import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;

/**
 * 展示角色对应的模块和资源授权情况。
 * @author PKAQ
 */
@Data
@Schema(title = "角色持有的资源VO")
public class RoleGrantedModuleVo implements Vo {
    @Schema(description = "模块/资源集合")
    private Collection<ModuleDetailVo> modules;

    @Schema(description = "选中的模块ID集合")
    private Set<Long> checkedModuleIds;
}

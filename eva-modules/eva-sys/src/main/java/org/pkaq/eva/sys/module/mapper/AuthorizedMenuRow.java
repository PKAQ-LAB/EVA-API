package org.pkaq.eva.sys.module.mapper;

import lombok.Data;
import org.pkaq.eva.sys.module.vo.ModuleMenuResourceVo;
import org.pkaq.eva.sys.module.vo.ModuleMenuVo;

/**
 * 已授权菜单的最小扁平投影，不承载业务实体或审计字段。
 * @author PKAQ
 * @date 2026-10-28
 */
@Data
public class AuthorizedMenuRow {
    // 授权菜单节点
    private ModuleMenuVo module;

    // 菜单关联的授权资源
    private ModuleMenuResourceVo resource;
}

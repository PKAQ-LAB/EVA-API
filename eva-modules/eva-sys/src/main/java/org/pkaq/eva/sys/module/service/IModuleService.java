package org.pkaq.eva.sys.module.service;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.pkaq.eva.sys.module.bo.ModuleAoeBo;
import org.pkaq.eva.sys.module.bo.ModuleQueryBo;
import org.pkaq.eva.sys.module.bo.ModuleSortBo;
import org.pkaq.eva.sys.module.vo.ModuleDetailVo;
import org.pkaq.eva.sys.user.vo.UserResourceVo;

/**
 * 定义模块树维护与可见菜单查询的服务入口。
 * @author PKAQ
 */
public interface IModuleService {
    /**
     * 删除模块及相关资源。
     * 核验可编辑状态并同步处理父节点标记和关联授权。
     */
    void deleteModule(Set<Long> ids);

    /**
     * 新增或修改模块。
     * 核对上级关系、路由和资源变化，再通知授权缓存更新。
     */
    void editModule(ModuleAoeBo bo);

    /**
     * 读取模块详情。
     * 加载模块定义并补齐关联的接口资源。
     */
    ModuleDetailVo getModule(Long id);

    /**
     * 查询模块树。
     * 按查询条件组织模块及其上下级关系。
     */
    Collection<ModuleDetailVo> list(ModuleQueryBo queryBo);

    /**
     * 保存模块排序。
     * 更新相关节点顺序并保持层级关系一致。
     */
    void sortModule(ModuleSortBo switchModule);

    /**
     * 检查模块标识是否重复。
     * 根据当前模块及目标值排除自身后查重。
     */
    boolean checkUnique(ModuleAoeBo module);

    /**
     * 获取用户可访问模块。
     * 根据用户关联角色和授权资源确定模块集合。
     */
    List<UserResourceVo> fetchModuleByUid(Long uid);
}

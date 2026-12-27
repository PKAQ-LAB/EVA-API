package org.pkaq.eva.sys.role.service;

import java.util.Set;
import org.pkaq.eva.core.mvc.bo.IdCodeBo;
import org.pkaq.eva.sys.role.bo.RoleResourceRefBo;
import org.pkaq.eva.sys.role.bo.RoleUserRefBo;
import org.pkaq.eva.sys.role.vo.RoleGrantedModuleVo;
import org.pkaq.eva.sys.role.vo.RoleGrantedUserVo;

/**
 * 定义角色维护、资源授权和用户分配的业务接口。
 */
public interface IRoleService {

    /**
     * 删除可维护角色。
     * 检查只读限制，处理相关授权关系和受影响用户。
     */
    void delete(Set<Long> ids);

    /**
     * 核实角色唯一性。
     * 排除当前角色后比较同名或同编码记录。
     */
    boolean isUnique(IdCodeBo idCodeBo);

    /**
     * 获取角色授权选项。
     * 在允许分配的模块资源范围内标识该角色已有授权。
     */
    RoleGrantedModuleVo fetchResource(RoleResourceRefBo roleModule);

    /**
     * 保存角色资源授权。
     * 核验资源范围并更新关联，使受影响用户的旧权限失效。
     */
    void grantResource(RoleResourceRefBo role);

    /**
     * 查询角色成员。
     * 按角色和当前可见范围读取关联用户。
     */
    RoleGrantedUserVo listUser(Long roleId, Long deptId);

    /**
     * 调整角色成员。
     * 核对目标用户和角色资格，更新授权关系与权限版本。
     */
    void grantUser(RoleUserRefBo role);
}

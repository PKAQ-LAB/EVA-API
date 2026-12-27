package org.pkaq.eva.sys.user.service;

import java.util.List;
import java.util.Set;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.sys.user.bo.RePwdBo;
import org.pkaq.eva.sys.user.bo.UserAoeBo;
import org.pkaq.eva.sys.user.bo.UserCheckBo;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.vo.UserDetailVo;
import org.pkaq.eva.sys.user.vo.UserListVo;

/**
 * 定义用户资料、账号及角色关系的管理入口。
 * @author PKAQ
 */
public interface IUserService {
    /**
     * 修改当前用户密码。
     * 核实当前身份和原凭据后更新密码，处理旧登录状态。
     */
    void repwd(RePwdBo rePwdBo);

    /**
     * 删除受管理账号。
     * 规范目标集合并检查只读限制，处理关联权限和登录状态。
     */
    void delete(Set<Long> param);

    /**
     * 按条件读取用户集合。
     * 限制到指定账号范围并用调用方提供的转换逻辑整理结果。
     */
    List<UserListVo> listUser(UserQueryBo queryBo);

    /**
     * 分页读取用户档案。
     * 在可见范围内查询账号与档案，转换为管理列表。
     */
    PageVo<UserListVo> listPage(UserQueryBo queryBo);

    /**
     * 批量变更账号状态。
     * 排除只读账号并使本次冻结涉及的有效登录失效。
     */
    void updateUser(Set<Long> ids);

    /**
     * 获取单个用户资料。
     * 读取账号和档案，补齐角色与岗位选择供查看和编辑。
     */
    UserDetailVo getUser(Long id);

    /**
     * 保存用户资料与关联配置。
     * 校验唯一性、部门及内置保护，分别处理账号、档案和授权。
     */
    void saveUser(UserAoeBo user);

    /**
     * 检查用户标识是否占用。
     * 按登录账号或档案编码查询冲突并区分当前用户。
     */
    boolean checkUnique(UserCheckBo user);
}

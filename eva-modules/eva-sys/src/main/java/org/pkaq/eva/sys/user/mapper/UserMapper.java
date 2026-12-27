package org.pkaq.eva.sys.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.io.Serializable;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.pkaq.eva.core.annotation.Ignore;
import org.pkaq.eva.mybatis.util.PageResult;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.springframework.stereotype.Repository;

/**
 * 用户管理Mapper
 *
 * @author PKAQ
 */
@Mapper
@Repository
public interface UserMapper extends BaseMapper<UserEntity> {

    /**
     * 详情左联管理档案，纯注册账号也可管理。
     * 关联账号与档案读取维护所需的完整字段。
     */
    @Override
    UserEntity selectById(@Param("id") Serializable id);

    /**
     * 查询账号与可选管理档案列表。
     * 按筛选条件和目标编号限制账号档案查询范围。
     */
    List<UserEntity> selectManagedList(@Param("query") UserQueryBo query, @Param("postIds") List<Long> postIds);

    /**
     * 分页查询账号与可选管理档案。
     * 关联账号和档案，并在原查询条件下执行分页。
     */
    PageResult<UserEntity> selectManagedPage(PageResult<UserEntity> page,
            @Param("query") UserQueryBo query, @Param("postIds") List<Long> postIds);

    /**
     * 查询账号或档案工号重复项。
     * 统计与提交账号或档案标识相同的其他记录。
     */
    @Ignore
    Long countDuplicate(@Param("account") String account, @Param("code") String code, @Param("id") Long id);

    /**
     * 统计指定部门的未删除账号。
     * 供组织删除前核查现有人员引用。
     */
    @Ignore
    Long countDepartmentAccounts(@Param("ids") Set<Long> ids);

    /**
     * 检查只读账号及受保护工号。
     * 判断待修改集合中是否包含只读用户。
     */
    @Ignore
    Long countReadOnlyAccounts(@Param("ids") Set<Long> ids);

    /**
     * 根据用户ID获取包含模块与角色的用户信息
     * 按用户编号汇集角色和授权模块信息。
     */
    @Ignore
    UserEntity getUserWithModuleAndRoleById(String userId);

    /**
     * 切换锁定状态
     * 按指定用户集合更新锁定等管理状态。
     */
    void change(Set<Long> ids);

    /**
     * 自增用户权限版本号
     * 使旧登录身份在后续请求时重新验证授权。
     *
     * @param userId 用户ID
     * @return 影响行数
     */
    @Update("UPDATE SYS_ACCOUNT SET PERM_VER = COALESCE(PERM_VER, 0) + 1 WHERE ID = #{userId} AND DELETED = 0")
    int incrementPermVer(@Param("userId") Long userId);
}

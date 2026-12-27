package org.pkaq.eva.sys.user.convert;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.pkaq.eva.core.enums.BaseEnum;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.sys.user.bo.UserAoeBo;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.bo.UserTenantAdminBo;
import org.pkaq.eva.sys.user.entity.UserEntity;
import org.pkaq.eva.sys.user.vo.UserDetailVo;
import org.pkaq.eva.sys.user.vo.UserListVo;
import org.pkaq.eva.sys.user.vo.UserSimpleVo;

/**
 * 在用户资料、持久化实体及展示视图之间转换。
 * @author PKAQ
 */
@Mapper(config = MapConvertConfig.class, imports = {BaseEnum.class, FrozenEnumm.class})
public interface UserConvert {

    /**
     * 输出账号管理列表行。
     * 将登录身份和档案摘要映射为列表展示字段。
     */
    UserListVo entityToListVo(UserEntity entity);

    /**
     * 转换用户维护资料。
     * 将表单输入整理为账号与档案保存流程使用的数据。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, bo == null ? null : bo.getFrozen()))")
    UserEntity boToEntity(UserAoeBo bo);

    /**
     * 转换用户维护资料。
     * 将表单输入整理为账号与档案保存流程使用的数据。
     */
    @Mapping(target = "frozen", expression = "java(BaseEnum.of(FrozenEnumm.class, "
            + "queryBo == null ? null : queryBo.getFrozen()))")
    UserEntity boToEntity(UserQueryBo queryBo);

    /**
     * 转换用户维护资料。
     * 将表单输入整理为账号与档案保存流程使用的数据。
     */
    UserEntity boToEntity(UserTenantAdminBo bo);

    /**
     * 输出账号管理列表行。
     * 将登录身份和档案摘要映射为列表展示字段。
     */
    List<UserListVo> entityToListVo(List<UserEntity> list);

    /**
     * 生成用户详情。
     * 映射账号、个人资料、组织及审计字段。
     */
    @Mapping(target = "assignedRoles", ignore = true)
    UserDetailVo entityToDetailVo(UserEntity user);

    /**
     * 生成用户简要信息。
     * 仅保留用户选择等轻量场景需要的字段。
     */
    List<UserSimpleVo> entityToSimpleVo(List<UserEntity> user);
}

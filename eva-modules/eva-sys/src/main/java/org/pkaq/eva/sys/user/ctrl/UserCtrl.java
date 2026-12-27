package org.pkaq.eva.sys.user.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.mybatis.permission.PostScopeRead;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.post.service.UserPostRefSerivce;
import org.pkaq.eva.sys.role.service.UserRoleRefSerivce;
import org.pkaq.eva.sys.user.bo.RePwdBo;
import org.pkaq.eva.sys.user.bo.UserAoeBo;
import org.pkaq.eva.sys.user.bo.UserCheckBo;
import org.pkaq.eva.sys.user.bo.UserGrantBo;
import org.pkaq.eva.sys.user.bo.UserPostBo;
import org.pkaq.eva.sys.user.bo.UserQueryBo;
import org.pkaq.eva.sys.user.service.UserService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理控制器
 * @author PKAQ
 */
@Tag(name = "用户管理")
@RestController
@RequestMapping("/sys/account")
@RequiredArgsConstructor
public class UserCtrl extends Ctrl {
    // 用户管理服务
    private final UserService service;

    // 用户角色分配服务
    private final UserRoleRefSerivce userRoleRefSerivce;

    // 用户岗位分配服务
    private final UserPostRefSerivce userPostRefSerivce;

    /**
     * 校验账号或编码唯一性。     *
     * 按登录账号或档案编码查询冲突并区分当前用户。
     * @param bo 校验参数
     * @return 响应结果
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验账号唯一性")
    public Response<Object> checkUnique(@Parameter(name = "bo", description = "要进行校验的参数")
                                        @RequestBody @Valid UserCheckBo bo) {
        // 用户查重至少需要账号或业务编码
        if (!StringUtils.hasText(bo.getAccount()) && !StringUtils.hasText(bo.getCode())) {
            SysCodes.CHECKFIELD_ALREADY_EXIST.newException();
        }
        boolean exist = this.service.checkUnique(bo);

        // 检测到冲突后按实际提供的字段反馈重复原因
        if (exist) {
            // 只校验编码时提示用户编码冲突
            if (!StringUtils.hasText(bo.getAccount())) {
                return failure(SysCodes.CODE_ALREADY_EXIST);
            }
            // 只校验账号时提示登录账号冲突
            else if (!StringUtils.hasText(bo.getCode())) {
                return failure(SysCodes.ACCOUNT_ALREADY_EXIST);
            } else {
                return failure(SysCodes.ACCOUNT_OR_CODE_ALREADY_EXIST);
            }
        }

        return success();
    }

    /**
     * 修改密码。     *
     * 核实当前身份和原凭据后更新密码，处理旧登录状态。
     * @param rePwdBo 修改密码参数
     * @return 响应结果
     */
    @PostMapping("/repwd")
    @Operation(summary = "重新设置密码")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "重新设置了本人密码")
    public Response<Object> repwd(@Parameter(name = "rePwdBo", description = "用户对象")
                                  @RequestBody RePwdBo rePwdBo) {
        this.service.repwd(rePwdBo);
        return success();
    }

    /**
     * 删除用户。     *
     * 校验目标编号后交给账号维护服务处理。
     * @param ids 用户 ID 集合
     * @return 响应结果
     */
    @PostMapping("/del")
    @Operation(summary = "根据ID删除/批量删除记录")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了用户[{0}]", args = {"param:0.param"})
    public Response<Object> del(@Parameter(name = "ids", description = "[记录ID]")
                                @RequestBody @Valid SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids);

        this.service.delete(ids.getParam());
        return success();
    }

    /**
     * 新增或编辑用户。     *
     * 将账号、档案和授权选择交给统一保存流程。
     * @param bo 用户参数
     * @return 响应结果
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑记录")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了用户信息[{0}]", args = {"param:0.id"})
    public Response<Object> edit(@Parameter(name = "UserAoeBo", description = "用户对象")
                                 @RequestBody UserAoeBo bo) {
        this.service.saveUser(bo);
        return success();
    }

    /**
     * 授权用户角色。     *
     * 通过用户角色关系服务校验并保存角色选择。
     * @param bo 用户角色授权参数
     * @return 响应结果
     */
    @PostMapping("/grant")
    @Operation(summary = "授权角色")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "重新授权了用户角色[{0}]", args = {"param:0.userId"})
    public Response<Object> grant(@Parameter(name = "bo", description = "授权角色")
                                  @RequestBody @Valid UserGrantBo bo) {
        this.userRoleRefSerivce.saveRoles(bo);
        return success(null, CommonCodes.SAVE_SUCCESS);
    }

    /**
     * 授权用户岗位。     *
     * 通过用户岗位关系服务维护所选岗位。
     * @param bo 用户岗位授权参数
     * @return 响应结果
     */
    @PostMapping("/grantPost")
    @Operation(summary = "授权岗位")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "重新授权了用户岗位[{0}]", args = {"param:0.userId"})
    public Response<Object> grantPost(@Parameter(name = "bo", description = "授权岗位")
                                      @RequestBody @Valid UserPostBo bo) {
        this.userPostRefSerivce.savePosts(bo);
        return success(null, CommonCodes.SAVE_SUCCESS);
    }

    /**
     * 分页查询用户。     *
     * 将组织及账号等筛选条件传给分页查询。
     * @param bo 查询条件
     * @return 响应结果
     */
    @PostScopeRead
    @GetMapping("/list")
    @Operation(summary = "列表查询")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了用户列表[{0}]", args = {"param:0"})
    public Response<Object> list(@Parameter(name = "condition", description = "用户对象")
                                 UserQueryBo bo) {
        return success(this.service.listPage(bo));
    }

    /**
     * 查询用户详情。     *
     * 按用户编号返回账号详情与实际关联的角色和岗位。
     * @param id 用户 ID
     * @return 响应结果
     */
    @PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID获取记录信息")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了用户信息[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "记录ID")
                                @PathVariable("id") Long id) {
        return this.success(this.service.getUser(id));
    }

    /**
     * 切换用户冻结状态。     *
     * 将目标账号集合和操作参数交给用户状态维护流程。
     * @param param 用户 ID 集合
     * @return 响应结果
     */
    @PostMapping("/switch")
    @Operation(summary = "锁定/解锁")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "锁定/解锁了用户[{0}]", args = {"param:0.param"})
    public Response<Object> change(@Parameter(name = "param", description = "用户[id]")
                                   @RequestBody SingleArray<Long> param) {
        CommonCodes.NULL_ID.assertNotNull(param.getParam());

        this.service.updateUser(param.getParam());
        return success();
    }
}

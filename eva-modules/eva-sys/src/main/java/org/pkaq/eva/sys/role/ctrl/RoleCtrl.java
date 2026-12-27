package org.pkaq.eva.sys.role.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.IdCodeBo;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.mybatis.permission.PostScopeRead;
import org.pkaq.eva.sys.role.bo.RoleAoeBo;
import org.pkaq.eva.sys.role.bo.RoleQueryBo;
import org.pkaq.eva.sys.role.bo.RoleResourceRefBo;
import org.pkaq.eva.sys.role.bo.RoleUserRefBo;
import org.pkaq.eva.sys.role.service.RoleService;
import org.pkaq.eva.web.mvc.ctrl.StdCtrl;
import org.springframework.web.bind.annotation.*;

/**
 * 角色管理
 *
 * @author PKAQ
 */
@Tag(name = "角色管理")
@RestController
@RequestMapping("/sys/role")
@RequiredArgsConstructor
public class RoleCtrl extends StdCtrl<RoleService> {

    /**
     * 查看角色详情。
     * 按角色编号读取可回显的基础配置和数据范围。
     */
    @Override
    @PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID获取角色详情")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了角色信息[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "角色ID")
                                @PathVariable("id") long id) {
        return success(this.service.getRole(id));
    }

    /**
     * 检查角色信息是否重复。
     * 将角色编码或名称提交给唯一性查询。
     */
    @Override
    @PostMapping("/checkUnique")
    @Operation(summary = "校验角色编码唯一性")
    public Response<Object> checkUnique(@RequestBody IdCodeBo bo) {
        return this.service.isUnique(bo) ? failure() : success();
    }

    /**
     * 变更角色状态。
     * 把目标角色和锁定值传给状态维护流程。
     */
    @Override
    @PostMapping("/switch")
    @Operation(summary = "锁定/解锁角色")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了角色状态[{0}]", args = {"param:0"})
    public Response<Object> change(@RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.service.switchFrozen(ids);
        return success();
    }

    /**
     * 获取角色授权选项。
     * 在允许分配的模块资源范围内标识该角色已有授权。
     */
    @GetMapping({"/fetchResource"})
    @Operation(summary = "获得角色绑定的菜单资源列表")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了角色授权资源[{0}]", args = {"param:0"})
    public Response<Object> fetchResource(@Parameter(name = "role", description = "包含角色对象属性的查询条件")
                                          RoleResourceRefBo role) {
        return success(this.service.fetchResource(role));
    }

    /**
     * 保存角色资源授权。
     * 核验资源范围并更新关联，使受影响用户的旧权限失效。
     */
    @PostMapping({"/grantResource"})
    @Operation(summary = "保存角色模块关系")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "更新了角色资源授权[{0}]", args = {"param:0.roleId"})
    public Response<Object> grantResource(@Parameter(name = "param", description = "角色详情")
                                          @RequestBody RoleResourceRefBo roleAoeBo) {
        this.service.grantResource(roleAoeBo);
        return success();
    }

    /**
     * 查询角色成员。
     * 按角色和当前可见范围读取关联用户。
     */
    @GetMapping({"/listUser"})
    @Operation(summary = "获得角色绑定的用户列表")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了角色授权用户[{0}]", args = {"param:0"})
    public Response<Object> listUser(@Parameter(name = "roleEntity", description = "包含角色对象属性的查询条件", required = true)
                                     @RequestParam Long roleId,
                                     @RequestParam(required = false) Long deptId) {
        return success(this.service.listUser(roleId, deptId));
    }

    /**
     * 调整角色成员。
     * 核对目标用户和角色资格，更新授权关系与权限版本。
     */
    @PostMapping({"/grantUser"})
    @Operation(summary = "保存角色用户关系")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "更新了角色授权用户[{0}]", args = {"param:0.roleId"})
    public Response<Object> grantUser(@Parameter(name = "param", description = "角色用户id关系")
                                      @RequestBody @Valid RoleUserRefBo role) {
        this.service.grantUser(role);
        return success();
    }

    /**
     * 提交角色删除请求。
     * 传递选中角色编号并由业务层检查引用和只读限制。
     */
    @Override
    @PostMapping("/del")
    @Operation(summary = "根据ID删除/批量删除角色")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了角色[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[角色id]")
                                @RequestBody SingleArray<Long> ids) {

        // 参数非空校验
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        this.service.delete(ids.getParam());
        return success();
    }

    /**
     * 提交角色配置。
     * 按新增或编辑场景校验角色编码和数据范围。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增记录", description = "新增/编辑记录")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了角色信息[{0}]", args = {"param:0"})
    public Response<Object> save(@Parameter(name = "formdata", description = "模型对象")
                                 @RequestBody RoleAoeBo bo) {
        this.service.editUniqueCode(bo);
        return success();
    }

    /**
     * 查询角色管理列表。
     * 应用搜索条件和分页参数返回角色摘要。
     */
    @PostScopeRead
    @GetMapping("/list")
    @Operation(summary = "分页查询", description = "列表查询")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了角色列表[{0}]", args = {"param:0"})
    public Response<Object> list(RoleQueryBo page) {
        return this.success(this.service.listPage(page));
    }
}

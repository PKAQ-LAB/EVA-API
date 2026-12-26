package org.pkaq.core.mybatis.mvc.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.Getter;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.core.mybatis.mvc.service.StdTreeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Controller 基类
 *
 * @author S.PKAQ
 */
@Getter
public abstract class StdTreeCtrl<T extends StdTreeService, E extends StdTreeEntity> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;


    /**
     * 校验 code 唯一性。
     * 以业务唯一键检查是否存在冲突记录。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验 code 唯一性")
    public Response<Object> checkUnique(@Parameter(name = "entity", description = "要进行校验的参数")
                                        @RequestBody E entity) {
        boolean exist = null != entity && StringUtils.hasText(entity.getCode()) && this.service.count(entity) > 0;
        return exist ? failure() : success();
    }

    /**
     * 根据实体类属性获取对应树结构。
     * 使用节点属性过滤树中的记录。
     */
    @GetMapping("/list")
    @Operation(summary = "根据实体类属性获取对应树结构")
    public Response<Object> listOrgByAttr(@Parameter(name = "entity", description = "{key: value}") E entity) {
        return success(this.service.lisTree(entity));
    }

    /**
     * 根据 ID 获取节点信息。
     * 按主键读取单个组织节点。
     */
    @GetMapping("/get/{id}")
    @Operation(summary = "根据 ID 获取节点信息")
    public Response<Object> getOrg(@Parameter(name = "id", description = "鑺傜偣ID")
                                   @PathVariable("id") Long id) {
        return success(this.service.get(id));
    }

    /**
     * 根据ID删除/批量删除节点。
     * 核验节点编号集合后按树结构约束处理删除。
     */
    @PostMapping("/del")
    @Operation(summary = "根据ID删除/批量删除节点")
    //@PreAuthorize("hasRole('ADMIN')")
    public Response<Object> delOrg(@Parameter(name = "ids", description = "[鑺傜偣ID]")
                                   @RequestBody SingleArray<Long> ids) {
        // 参数非空校验
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        // 判断上级节点是否还有其它子节点；没有则更新 isleaf。
        return this.service.delete(ids.getParam());
    }

    /**
     * 编辑节点信息。
     * 交由树服务维护节点资料及其父子关系。
     */
    @PostMapping("/edit")
    @Operation(summary = "编辑节点信息")
    public Response<Object> editOrg(@Parameter(name = "entity", description = "节点信息")
                                    @RequestBody E entity) {
        this.service.edit(entity);
        return success();
    }

    /**
     * 排序节点信息。
     * 交换指定节点的排序位置并返回操作结果。
     */
    @PostMapping("/sort")
    @Operation(summary = "排序节点信息")
    public Response<Object> sortOrg(@Parameter(name = "entity", description = "{id,orders}")
                                    @RequestBody E[] switchObj) {
        this.service.swtich(switchObj);
        return success();
    }

    /**
     * 切换节点可用状态。
     * 按传入节点更新启用状态。
     */
    @PostMapping("/switchStatus")
    @Operation(summary = "切换节点可用状态")
    public Response<Object> switchStatus(@Parameter(name = "id", description = "鑺傜偣Id")
                                         @RequestBody E entity) {
        this.service.changeStatus(entity);
        return success();
    }
}

package org.pkaq.core.mybatis.mvc.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.mvc.vo.Vo;
import org.pkaq.core.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.core.mybatis.mvc.service.StdTreeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.function.Function;

@Tag(name = "通用树形节点", description = "维护树形节点，查询仅返回业务显式映射的视图")
@Getter
public abstract class StdTreeCtrl<T extends StdTreeService, E extends StdTreeEntity> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;

    @PostMapping("/checkUnique")
    @Operation(summary = "校验编码唯一性", description = "精确匹配编码并排除当前节点")
    public Response<Object> checkUnique(@Parameter(name = "entity", description = "要进行校验的参数")
                                        @RequestBody E entity) {
        boolean exist = null != entity && StringUtils.hasText(entity.getCode()) && this.service.count(entity) > 0;
        return exist ? failure() : success();
    }

    /**
     * 提供树形节点的查询视图转换器。
     * 默认不返回数据，子类可提供 MapStruct 方法引用。由节点视图决定是否递归展示子节点。
     */
    protected Function<E, ? extends Vo> queryMapper() {
        return null;
    }

    @GetMapping("/list")
    @Operation(summary = "查询树结构", description = "按条件读取树，仅返回业务映射的节点视图")
    public Response<Object> listOrgByAttr(@Parameter(name = "entity", description = "{key: value}") E entity) {
        return success(QueryViews.list(this.service.lisTree(entity), queryMapper()));
    }

    @GetMapping("/get/{id}")
    @Operation(summary = "查询节点", description = "按主键读取节点，仅返回业务映射的视图")
    public Response<Object> getOrg(@Parameter(name = "id", description = "节点编号")
                                   @PathVariable("id") Long id) {
        return success(QueryViews.one((E) this.service.get(id), queryMapper()));
    }

    @PostMapping("/del")
    @Operation(summary = "删除节点", description = "根据目标编号和子节点关系检查删除条件")
    public Response<Object> delOrg(@Parameter(name = "ids", description = "节点编号集合")
                                   @RequestBody SingleArray<Long> ids) {
        // 参数非空校验
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        // 判断上级节点是否还有其它子节点；没有则更新 isleaf。
        return this.service.delete(ids.getParam());
    }

    @PostMapping("/edit")
    @Operation(summary = "编辑节点信息", description = "保存节点并维护父子关系")
    public Response<Object> editOrg(@Parameter(name = "entity", description = "节点信息")
                                    @RequestBody E entity) {
        this.service.edit(entity);
        return success();
    }

    @PostMapping("/sort")
    @Operation(summary = "排序节点信息", description = "交换节点的排序位置")
    public Response<Object> sortOrg(@Parameter(name = "entity", description = "{id,orders}")
                                    @RequestBody E[] switchObj) {
        this.service.swtich(switchObj);
        return success();
    }

    @PostMapping("/switchStatus")
    @Operation(summary = "切换节点可用状态", description = "切换节点及其关联下级的可用状态")
    public Response<Object> switchStatus(@Parameter(name = "id", description = "节点状态参数")
                                         @RequestBody E entity) {
        this.service.changeStatus(entity);
        return success();
    }
}

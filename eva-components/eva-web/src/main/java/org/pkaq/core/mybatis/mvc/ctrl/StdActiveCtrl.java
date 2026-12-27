package org.pkaq.core.mybatis.mvc.ctrl;

import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.mvc.vo.Vo;
import org.pkaq.core.mybatis.mvc.service.StdActiveService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.function.Function;

@Tag(name = "通用单表记录", description = "维护单表记录，查询仅返回业务显式映射的视图")
@Getter
public abstract class StdActiveCtrl<T extends StdActiveService, E extends Model> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;

    @PostMapping("del")
    @Operation(summary = "删除记录", description = "根据ID删除/批量删除记录")
    public Response del(@Parameter(name = "ids", description = "[记录ID]")
                        @RequestBody SingleArray<Long> ids) {

        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        this.service.delete(ids.getParam());
        return success(null, CommonCodes.DELETE_SUCCESS);
    }

    @PostMapping("edit")
    @Operation(summary = "保存记录", description = "新增或编辑记录，默认不返回数据，子类可提供保存结果视图")
    public Response save(@Parameter(name = "formdata", description = "模型对象")
                         @RequestBody E entity) {
        this.service.merge(entity);
        return success(toSaveVo(entity), CommonCodes.SAVE_SUCCESS);
    }

    /**
     * 转换保存成功后允许返回的业务数据。
     * 默认不返回实体，子类按字段可见范围显式转换为独立的视图对象。
     */
    protected Vo toSaveVo(E entity) {
        return null;
    }

    /**
     * 提供单表记录的查询视图转换器。
     * 默认不返回数据，子类可提供 MapStruct 方法引用。
     */
    protected Function<E, ? extends Vo> queryMapper() {
        return null;
    }

    @GetMapping("list")
    @Operation(summary = "分页查询", description = "按页查询，仅在提供视图映射时返回分页数据")
    public Response list(@Parameter(name = "condition", description = "模型对象")
                         E entity,
                         @Parameter(description = "页码") Integer pageNo,
                         @Parameter(description = "每页条数") Integer pageSize) {
        return success(QueryViews.page(this.service.listPage(entity, pageNo, pageSize), queryMapper()));
    }

    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID查询", description = "按主键读取记录，仅返回业务映射的视图")
    public Response get(@Parameter(name = "id", description = "记录ID")
                        @PathVariable("id") String id) {
        return success(QueryViews.one((E) this.service.getById(id), queryMapper()));
    }
}

package org.pkaq.core.mybatis.mvc.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import org.pkaq.core.annotation.NoRepeatSubmit;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.core.mvc.vo.Vo;
import org.pkaq.core.mybatis.mvc.entity.StdLineEntity;
import org.pkaq.core.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.core.mybatis.mvc.service.StdMultiService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.function.Function;

@Tag(name = "通用主从单据", description = "维护主从单据，查询仅返回业务显式映射的视图")
@Getter
public abstract class StdMultiCtrl<T extends StdMultiService, E extends StdMultiEntity> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;

    @PostMapping("/del")
    @Operation(summary = "删除记录", description = "根据ID删除/批量删除记录")
    @NoRepeatSubmit
    public Response del(@Parameter(name = "ids", description = "[记录ID]")
                        @RequestBody SingleArray<Long> ids) {

        CommonCodes.NULL_ID.assertNotNull(ids.getParam());

        this.service.delete(ids.getParam());
        return success(null, CommonCodes.DELETE_SUCCESS);
    }

    @PostMapping("/edit")
    @Operation(summary = "保存记录", description = "新增或编辑记录，默认不返回数据，子类可提供保存结果视图")
    @NoRepeatSubmit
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
     * 提供主从单据的查询视图转换器。
     * 默认不返回数据，子类可提供 MapStruct 方法引用。由主表视图决定是否包含明细。
     */
    protected Function<E, ? extends Vo> queryMapper() {
        return null;
    }

    /**
     * 提供独立明细查询的视图转换器。
     * 主表的映射不授予明细字段可见性，子类应按业务单独提供。
     */
    protected Function<StdLineEntity, ? extends Vo> lineQueryMapper() {
        return null;
    }

    @GetMapping("/list")
    @Operation(summary = "分页查询", description = "按页查询，仅在提供视图映射时返回分页数据")
    @NoRepeatSubmit
    public Response list(@Parameter(name = "condition", description = "模型对象")
                         E entity,
                         @Parameter(description = "页码") Integer pageNo,
                         @Parameter(description = "每页条数") Integer pageSize) {
        return success(QueryViews.page(this.service.listPage(entity, pageNo, pageSize), queryMapper()));
    }

    @GetMapping("/listAll")
    @Operation(summary = "查询全部", description = "仅返回业务映射的记录视图，不分页")
    @NoRepeatSubmit
    public Response listAll(@Parameter(name = "condition", description = "模型对象")
                            E entity) {
        return success(QueryViews.list(this.service.list(entity), queryMapper()));
    }

    @GetMapping("/getMain/{id}")
    @Operation(summary = "查询主表明细", description = "按主键读取主表，仅返回业务映射的视图")
    @NoRepeatSubmit
    public Response getMain(@Parameter(name = "id", description = "记录ID")
                            @PathVariable("id") String id) {
        return success(QueryViews.one((E) this.service.getMain(id), queryMapper()));
    }

    @GetMapping("/getLine/{mainId}")
    @Operation(summary = "查询子表明细", description = "按主键查找明细，仅返回独立映射的明细视图")
    @NoRepeatSubmit
    public Response getLine(@Parameter(name = "mainId", description = "主表id")
                            @PathVariable("mainId") String mainId) {
        return success(QueryViews.list(this.service.getLine(mainId), lineQueryMapper()));
    }

    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID查询", description = "按主键读取单据，仅返回业务映射的视图")
    @NoRepeatSubmit
    public Response get(@Parameter(name = "id", description = "记录ID")
                        @PathVariable("id") String id) {
        return success(QueryViews.one((E) this.service.getById(id), queryMapper()));
    }

    @GetMapping("/get")
    @Operation(summary = "根据条件查询一条", description = "按条件读取单据，仅返回业务映射的视图")
    @NoRepeatSubmit
    public Response get(@Parameter(name = "entity", description = "查询条件")
                        E entity) {
        return success(QueryViews.one((E) this.service.getByEntity(entity), queryMapper()));
    }
}

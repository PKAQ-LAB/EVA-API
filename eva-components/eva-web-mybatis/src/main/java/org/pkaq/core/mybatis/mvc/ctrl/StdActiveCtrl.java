package org.pkaq.core.mybatis.mvc.ctrl;

import com.baomidou.mybatisplus.spring.activerecord.Model;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

/**
 * Controller 基类
 *
 * @author S.PKAQ
 */
@Getter
public abstract class StdActiveCtrl<T extends StdActiveService, E extends Model> extends Ctrl {
    // 当前模块业务服务
    @Autowired
    protected T service;

    /**
     * 删除记录。
     * 核对目标编号集合后批量删除记录。
     */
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
     * 分页查询。
     * 将过滤条件、页码和每页条数交给分页查询入口。
     */
    @GetMapping("list")
    @Operation(summary = "分页查询", description = "列表查询")
    public Response list(@Parameter(name = "condition", description = "模型对象")
                         E entity, Integer pageNo, Integer pageSize) {
        return this.success(this.service.listPage(entity, pageNo, pageSize));
    }

    /**
     * 根据ID查询。
     * 根据请求条件定位记录，并将查询结果封装为详情响应。
     */
    @GetMapping("/get/{id}")
    @Operation(summary = "根据ID查询", description = "根据ID获得记录信息")
    public Response get(@Parameter(name = "id", description = "记录ID")
                        @PathVariable("id") String id) {
        return this.success(this.service.getById(id));
    }
}

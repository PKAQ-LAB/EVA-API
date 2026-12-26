package org.pkaq.sys.dict.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.log.annotation.BizLog;
import org.pkaq.core.log.base.BizLogCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.sys.dict.bo.DictAoeBo;
import org.pkaq.sys.dict.service.DictService;
import org.pkaq.sys.dict.vo.DictListResponse;
import org.pkaq.sys.dict.vo.DictViewVo;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 字典管理控制器
 * @author PKAQ
 */
@Tag(name = "字典管理")
@RestController
@RequestMapping("/sys/dictionary")
@RequiredArgsConstructor
public class DictCtrl extends Ctrl {
    // 字典管理服务
    private final DictService service;

    /**
     * 根据类型从缓存中获取字典项。
     * 将字典编码交给查询服务并返回对应明细映射。
     *
     * @param code 字典类型
     * @return 字典项
     */
    @GetMapping("/query/{code}")
    @Operation(summary = "根据类型从缓存中获取字典项")
    public Response<Map<String, String>> query(@Parameter(name = "code", description = "字典类型")
                                               @PathVariable(name = "code") String code) {
        return this.success(this.service.queryDict(code));
    }

    /**
     * 获取字典列表。
     * 按当前用户可见范围返回已分类的主字典。
     *
     * @return 字典列表
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/list")
    @Operation(summary = "获取字典列表")
    public Response<List<DictViewVo>> listDict() {
        DictService.Listing listing = this.service.listWithCapability();
        return DictListResponse.fromSuccess(this.success(listing.data()), listing.businessWritable());
    }

    /**
     * 校验字典值是否属于指定字典。
     * 确认非空选项值属于指定类型的有效编码集合。
     *
     * @param type 字典类型
     * @param value 字典值
     * @return 校验结果
     */
    @GetMapping("/validate/{type}/{value}")
    @Operation(summary = "校验字典值是否属于指定字典")
    public Response<Boolean> validateItem(@Parameter(name = "type", description = "字典类型")
                                          @PathVariable("type") String type,
                                          @Parameter(name = "value", description = "字典值")
                                          @PathVariable("value") String value) {
        return this.success(this.service.validateItem(type, value));
    }

    /**
     * 根据 ID 获取字典。
     * 根据指定条件读取主项及明细，附带只读状态。
     *
     * @param id 字典 ID
     * @return 字典详情
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据 ID 获取字典")
    public Response<DictViewVo> getDict(@Parameter(name = "id", description = "字典 ID")
                                        @PathVariable("id") Long id,
                                        @org.springframework.web.bind.annotation.RequestParam(required = false)
                                        String category) {
        CommonCodes.NULL_ID.assertNotNull(id);
        DictAoeBo bo = new DictAoeBo();
        bo.setId(id);
        bo.setCategory(category);
        return this.success(this.service.getDict(bo));
    }

    /**
     * 根据编码获取字典。
     * 校验编码非空后构造详情查询条件。
     *
     * @param code 字典编码
     * @return 字典详情
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/get/type/{code}")
    @Operation(summary = "根据编码获取字典")
    public Response<DictViewVo> getDictByCode(@Parameter(name = "code", description = "字典编码")
                                              @PathVariable("code") String code) {
        // 按编码读取字典时拒绝空白编码
        if (!StringUtils.hasText(code)) {
            CommonCodes.PARAM_ERROR.newException();
        }
        DictAoeBo bo = new DictAoeBo();
        bo.setCode(code);
        bo.setType(code);
        return this.success(this.service.getDict(bo));
    }

    /**
     * 校验字典编码唯一性。
     * 按来源和当前主项标识识别其他字典的同名编码。
     *
     * @param bo 字典参数
     * @return 响应结果
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验 code")
    public Response<Object> checkUnique(@Parameter(name = "dictEntity", description = "要进行校验的参数")
                                        @RequestBody DictAoeBo bo) {
        boolean exist = bo != null && StringUtils.hasText(bo.getCode()) && this.service.checkUnique(bo);
        return exist ? this.failure() : this.success();
    }

    /**
     * 根据 ID 删除字典。
     * 检查主项编号后进入受权限控制的删除流程。
     *
     * @param id 字典 ID
     * @return 响应结果
     */
    @PostMapping("/del/{id}")
    @Operation(summary = "根据ID删除")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了字典[{0}]", args = {"param:0"})
    public Response<Object> deleteDict(@Parameter(name = "id", description = "字典 ID")
                                       @PathVariable("id") Long id) {
        CommonCodes.NULL_ID.assertNotNull(id);
        this.service.delDict(id);
        return success();
    }

    /**
     * 新增或编辑字典。
     * 将主项与明细一并交给字典服务校验保存。
     *
     * @param dictEntity 字典参数
     * @return 响应结果
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑字典")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了字典信息[{0}]", args = {"param:0"})
    public Response<Object> editDict(@Parameter(name = "dictEntity", description = "字典信息")
                                     @RequestBody @Valid DictAoeBo dictEntity) {
        this.service.edit(dictEntity);
        return this.success();
    }

    /**
     * 切换字典锁定状态。
     * 校验维护权限并排除禁止更改的字典。
     *
     * @param param 字典 ID 集合
     * @return 响应结果
     */
    @PostMapping("/switch")
    @Operation(summary = "锁定/解锁")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了字典状态[{0}]", args = {"param:0"})
    public Response<Object> switchFrozen(@Parameter(name = "param", description = "字典[id]")
                                         @RequestBody SingleArray<Long> param) {
        CommonCodes.NULL_ID.assertNotNull(param.getParam());

        this.service.switchFrozen(param);
        return success();
    }
}

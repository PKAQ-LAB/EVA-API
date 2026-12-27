package org.pkaq.eva.sys.post.ctrl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.log.annotation.BizLog;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.mybatis.permission.PostScopeRead;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.post.bo.PostAoeBo;
import org.pkaq.eva.sys.post.bo.PostQueryBo;
import org.pkaq.eva.sys.post.bo.PostSortBo;
import org.pkaq.eva.sys.post.service.PostService;
import org.pkaq.eva.web.mvc.ctrl.Ctrl;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 岗位管理 Controller
 *
 * @author dmz
 */
@Tag(name = "岗位管理")
@RestController
@RequestMapping("/sys/post")
@RequiredArgsConstructor
public class PostCtrl extends Ctrl {

    // 岗位管理服务
    private final PostService postService;

    /**
     * 检查岗位标识冲突。
     * 按输入条件查重，编辑时区分当前节点和其他节点。
     */
    @PostMapping("/checkUnique")
    @Operation(summary = "校验 code / title 在同一 pid 下是否唯一")
    public Response<Object> checkUnique(@Parameter(name = "bo", required = true, description = "岗位唯一性校验请求参数")
                                        @RequestBody PostAoeBo bo) {
        // 岗位判重至少需要编码或岗位名称
        if (!StringUtils.hasText(bo.getCode()) && !StringUtils.hasText(bo.getTitle())) {
            return failure(SysCodes.MISS_CODE_OR_NAME);
        }
        boolean exists = this.postService.checkUnique(bo);
        return exists ? failure(SysCodes.DUPLICATE_CODE_OR_NAME) : success();
    }

    /**
     * 查询岗位树。
     * 按筛选条件取得当前允许访问的岗位节点。
     */
    @PostScopeRead
    @GetMapping("/list")
    @Operation(summary = "获取岗位树")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了岗位树[{0}]", args = {"param:0"})
    public Response<Object> list(@Parameter(name = "query", description = "请求参数") PostQueryBo query) {
        return success(this.postService.list(query));
    }

    /**
     * 查看岗位详情。
     * 按编号读取节点并转换为维护视图。
     */
    @PostScopeRead
    @GetMapping("/get/{id}")
    @Operation(summary = "根据 ID 获取岗位详情")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了岗位信息[{0}]", args = {"param:0"})
    public Response<Object> get(@Parameter(name = "id", description = "岗位ID")
                                @PathVariable("id") Long id) {
        return success(this.postService.get(id));
    }

    /**
     * 保存岗位节点。
     * 区分新增与编辑，处理上级、排序和层级路径。
     */
    @PostMapping("/edit")
    @Operation(summary = "新增/编辑岗位")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了岗位信息[{0}]", args = {"param:0"})
    public Response<Object> edit(@Parameter(name = "bo", description = "岗位对象")
                                 @RequestBody @Validated PostAoeBo bo) {
        this.postService.edit(bo);
        return success();
    }

    /**
     * 删除选中的岗位。
     * 按编号集合进入树节点删除流程，避免误删其他层级。
     */
    @PostMapping("/del")
    @Operation(summary = "根据 ID 批量删除")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了岗位[{0}]", args = {"param:0"})
    public Response<Object> del(@Parameter(name = "ids", description = "[岗位ID]")
                                @RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.postService.del(ids.getParam());
        return success();
    }

    /**
     * 调整岗位顺序。
     * 按本次排序结果更新相关节点的位置。
     */
    @PostMapping("/sort")
    @Operation(summary = "同级拖拽排序")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "调整了岗位顺序[{0}]", args = {"param:0"})
    public Response<Object> sort(@Parameter(name = "bo", description = "{id, oldSort, newSort}")
                                 @RequestBody PostSortBo bo) {
        this.postService.sort(bo);
        return success();
    }

    /**
     * 切换岗位锁定状态。
     * 校验节点是否允许维护，并处理相关下级的可用状态。
     */
    @PostMapping("/switch")
    @Operation(summary = "切换冻结状态（级联子节点）")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了岗位冻结状态[{0}]", args = {"param:0"})
    public Response<Object> switchFrozen(@Parameter(name = "ids", description = "[岗位Id]")
                                         @RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.postService.switchFrozen(ids);
        return success();
    }
}

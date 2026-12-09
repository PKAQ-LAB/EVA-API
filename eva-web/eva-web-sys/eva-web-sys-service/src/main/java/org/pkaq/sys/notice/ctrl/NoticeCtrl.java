package org.pkaq.sys.notice.ctrl;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.log.annotation.BizLog;
import org.pkaq.core.log.base.BizLogCodes;
import org.pkaq.core.mvc.bo.SingleArray;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.pkaq.sys.notice.bo.NoticeAoeBo;
import org.pkaq.sys.notice.bo.NoticeQueryBo;
import org.pkaq.sys.notice.service.NoticeService;
import org.pkaq.sys.notice.vo.NoticeVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 提供通知信息的查询与维护入口。
 * @author PKAQ
 */
@RestController
@RequiredArgsConstructor
public class NoticeCtrl extends Ctrl {
    // 通知公告服务
    private final NoticeService noticeService;

    /**
     * 查询可公开展示的通知。
     * 只返回符合当前展示条件的公告。
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/notices")
    public Response<List<NoticeVo>> notices() {
        return success(this.noticeService.listAvailable());
    }

    /**
     * 检索通知公告。
     * 根据管理页面的筛选条件返回公告列表。
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/sys/notice/list")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了通知列表[{0}]", args = {"param:0"})
    public Response<Object> list(NoticeQueryBo queryBo) {
        return success(this.noticeService.list(queryBo));
    }

    /**
     * 查看公告详情。
     * 按编号读取标题、正文及发布状态。
     */
    @org.pkaq.core.mybatis.permission.PostScopeRead
    @GetMapping("/sys/notice/get/{id}")
    @BizLog(operateType = BizLogCodes.QUERY, description = "查询了通知[{0}]", args = {"param:0"})
    public Response<Object> get(@PathVariable("id") Long id) {
        return success(this.noticeService.get(id));
    }

    /**
     * 维护公告内容。
     * 区分新建与编辑，检查原记录能否修改后保存。
     */
    @PostMapping("/sys/notice/edit")
    @BizLog(operateType = BizLogCodes.EDIT, description = "编辑了通知[{0}]", args = {"param:0"})
    public Response<Object> edit(@RequestBody @Valid NoticeAoeBo bo) {
        this.noticeService.edit(bo);
        return success();
    }

    /**
     * 提交公告删除请求。
     * 将选定编号交给公告服务校验处理。
     */
    @PostMapping("/sys/notice/del")
    @BizLog(operateType = BizLogCodes.DELETE, description = "删除了通知[{0}]", args = {"param:0"})
    public Response<Object> del(@RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.noticeService.delete(ids.getParam());
        return success();
    }

    /**
     * 变更公告可用性。
     * 排除受保护公告后写入指定锁定状态。
     */
    @PostMapping("/sys/notice/switch")
    @BizLog(operateType = BizLogCodes.UPDATE, description = "切换了通知状态[{0}]", args = {"param:0"})
    public Response<Object> switchFrozen(@RequestBody SingleArray<Long> ids) {
        CommonCodes.NULL_ID.assertNotNull(ids.getParam());
        this.noticeService.switchFrozen(ids);
        return success();
    }
}

package org.pkaq.eva.sys.notice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.mybatis.util.PageResult;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.notice.bo.NoticeAoeBo;
import org.pkaq.eva.sys.notice.bo.NoticeQueryBo;
import org.pkaq.eva.sys.notice.entity.NoticeEntity;
import org.pkaq.eva.sys.notice.mapper.NoticeMapper;
import org.pkaq.eva.sys.notice.vo.NoticeVo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 通知服务。 @author PKAQ。
 */
@Service
@RequiredArgsConstructor
public class NoticeService {
    // 通知公告数据访问接口
    private final NoticeMapper noticeMapper;

    /**
     * 获取当前可用通知。
     * 按启用状态筛选通知并转换为展示资料。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public List<NoticeVo> listAvailable() {
        return this.noticeMapper.selectList(new LambdaQueryWrapper<NoticeEntity>()
                        .eq(NoticeEntity::getFrozen, FrozenEnumm.UN_FROZEN)
                        .orderByDesc(NoticeEntity::getDatetime)
                        .orderByDesc(NoticeEntity::getId))
                .stream().map(this::toVo).toList();
    }

    /**
     * 分页查询通知。
     * 根据管理页面的筛选条件返回公告列表。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public PageVo<NoticeVo> list(NoticeQueryBo queryBo) {
        NoticeQueryBo query = queryBo == null ? new NoticeQueryBo() : queryBo;
        LambdaQueryWrapper<NoticeEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getTitle()), NoticeEntity::getTitle, query.getTitle());
        wrapper.eq(StringUtils.hasText(query.getType()), NoticeEntity::getType, query.getType());
        wrapper.orderByDesc(NoticeEntity::getDatetime).orderByDesc(NoticeEntity::getId);
        PageResult<NoticeEntity> page = new PageResult<>(query.getPageNo(), query.getPageSize());
        return this.noticeMapper.selectPage(page, wrapper).map(this::toVo);
    }

    /**
     * 根据ID查询通知。
     * 按编号读取标题、正文及发布状态。
     */
    @TenantSchema
    @Transactional(readOnly = true)
    public NoticeVo get(Long id) {
        CommonCodes.NULL_ID.assertNotNull(id);
        NoticeEntity entity = this.noticeMapper.selectById(id);

        // 通知不存在时终止详情查询
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return null;
        }
        return toVo(entity);
    }

    /**
     * 新增或编辑通知。
     * 区分新建与编辑，检查原记录能否修改后保存。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class)
    public void edit(NoticeAoeBo bo) {
        // 保存通知前检查标题和类型等必填内容
        if (bo == null || !StringUtils.hasText(bo.getTitle()) || !StringUtils.hasText(bo.getType())) {
            CommonCodes.PARAM_ERROR.newException();
            return;
        }
        NoticeEntity entity = bo.getId() == null || bo.getId() == 0L
                ? new NoticeEntity() : requireEditable(bo.getId());
        entity.setTitle(bo.getTitle().trim());
        entity.setContent(bo.getContent());
        entity.setType(bo.getType().trim());
        entity.setAvatar(bo.getAvatar());
        entity.setDatetime(bo.getDatetime() == null ? LocalDateTime.now() : bo.getDatetime());

        // 仅在请求提供状态时解析对应的冻结标记
        if (bo.getFrozen() != null) {
            entity.setFrozen(resolveFrozen(bo.getFrozen()));
        }
        // 新建通知默认启用
        else if (entity.getId() == null) {
            entity.setFrozen(FrozenEnumm.UN_FROZEN);
        }
        this.noticeMapper.insertOrUpdate(entity);
    }

    /**
     * 批量删除通知。
     * 核验目标公告的可编辑状态后执行删除。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class)
    public void delete(Set<Long> ids) {
        // 删除通知必须选择目标记录
        if (CollectionUtils.isEmpty(ids)) {
            CommonCodes.NULL_ID.newException();
            return;
        }
        Long readOnlyCount = this.noticeMapper.selectCount(new LambdaQueryWrapper<NoticeEntity>()
                .in(NoticeEntity::getId, ids)
                .eq(NoticeEntity::getFrozen, FrozenEnumm.READ_ONLY));

        // 批量操作前排除受只读保护的通知
        if (readOnlyCount != null && readOnlyCount > 0L) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
        this.noticeMapper.deleteByIds(ids);
    }

    /**
     * 切换通知冻结状态。
     * 排除受保护公告后写入指定锁定状态。
     */
    @TenantSchema
    @Transactional(rollbackFor = Exception.class)
    public void switchFrozen(SingleArray<Long> ids) {
        // 切换通知状态必须选择目标记录
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            CommonCodes.NULL_ID.newException();
            return;
        }

        // 逐条检查所选通知是否允许切换状态
        for (Long id : ids.getParam()) {
            NoticeEntity entity = this.noticeMapper.selectById(id);

            // 跳过不存在或只读的通知
            if (entity == null || entity.getFrozen() == FrozenEnumm.READ_ONLY) {
                continue;
            }
            FrozenEnumm target = entity.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN : FrozenEnumm.FROZEN;
            this.noticeMapper.update(null, new LambdaUpdateWrapper<NoticeEntity>()
                    .eq(NoticeEntity::getId, id)
                    .set(NoticeEntity::getFrozen, target));
        }
    }

    /**
     * 检查公告能否维护。
     * 拒绝对不存在或内置只读的公告执行写操作。
     */
    private NoticeEntity requireEditable(Long id) {
        NoticeEntity entity = this.noticeMapper.selectById(id);

        // 通知不存在时禁止继续维护
        if (entity == null) {
            CommonCodes.CAN_NOT_FIND_RECORD.newException(id);
            return new NoticeEntity();
        }

        // 禁止修改只读通知
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
        return entity;
    }

    /**
     * 确定公告状态。
     * 按保存场景补齐或保留锁定值。
     */
    private FrozenEnumm resolveFrozen(Integer code) {
        // 逐项匹配通知允许使用的状态编码
        for (FrozenEnumm value : FrozenEnumm.values()) {
            // 命中状态编码时返回对应枚举
            if (value.getCode().equals(code)) {
                return value;
            }
        }
        CommonCodes.PARAM_ERROR.newException();
        return FrozenEnumm.UN_FROZEN;
    }

    /**
     * 转换公告视图。
     * 把公告内容及状态整理为前端展示字段。
     */
    private NoticeVo toVo(NoticeEntity entity) {
        NoticeVo vo = new NoticeVo();
        vo.setId(entity.getId());
        vo.setRevision(entity.getRevision() == null ? 0 : entity.getRevision());
        vo.setFrozen(entity.getFrozen());
        vo.setSort(entity.getSort() == null ? 0D : entity.getSort());
        vo.setCreateId(entity.getCreateId());
        vo.setCreateBy(entity.getCreateBy());
        vo.setUtcCreate(entity.getUtcCreate());
        vo.setModifyId(entity.getModifyId());
        vo.setModifyBy(entity.getModifyBy());
        vo.setUtcModify(entity.getUtcModify());
        vo.setRemark(entity.getRemark());
        vo.setTitle(entity.getTitle());
        vo.setContent(entity.getContent());
        vo.setType(entity.getType());
        vo.setAvatar(entity.getAvatar());
        vo.setDatetime(entity.getDatetime());
        return vo;
    }
}

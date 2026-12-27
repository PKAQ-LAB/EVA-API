package org.pkaq.eva.sys.dict.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.enums.FrozenEnumm;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.mybatis.mvc.entity.StdEntity;
import org.pkaq.eva.mybatis.mvc.service.StdService;
import org.pkaq.eva.mybatis.tenant.TenantSchema;
import org.pkaq.eva.sys.SysCodes;
import org.pkaq.eva.sys.dict.bo.DictAoeBo;
import org.pkaq.eva.sys.dict.bo.DictLineBo;
import org.pkaq.eva.sys.dict.cache.DictCacheHelper.Owner;
import org.pkaq.eva.sys.dict.cache.DictCacheHelper;
import org.pkaq.eva.sys.dict.convert.DictConvert;
import org.pkaq.eva.sys.dict.entity.DictEntity;
import org.pkaq.eva.sys.dict.entity.DictItemEntity;
import org.pkaq.eva.sys.dict.mapper.DictItemMapper;
import org.pkaq.eva.sys.dict.mapper.DictMapper;
import org.pkaq.eva.sys.dict.vo.DictViewVo;
import org.pkaq.eva.sys.version.ClientVersionChanges;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 单级字典管理服务
 *
 * @author PKAQ
 */
@Service
@Import({DictBusinessAccess.class, DictItemSnapshot.class})
@RequiredArgsConstructor
public class DictService extends StdService<DictMapper, DictEntity> implements IDictService {
    // 按数据归属隔离的字典缓存
    private final DictCacheHelper dictCacheHelper;

    // 字典明细数据访问接口
    private final DictItemMapper dictItemMapper;

    // 业务数据与持久化模型转换器
    private final DictConvert convert;

    // EVA 应用配置
    private final EvaConfig evaConfig;

    // 字典主记录与明细一致性读取器
    private final DictItemSnapshot itemSnapshot;

    // 业务字典数据来源及读写权限校验器
    private final DictBusinessAccess businessAccess;

    // 应用事件发布器
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 初始化字典缓存。
     * 从有效数据来源加载业务所需的字典条目。
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public void init() {
        // 启动没有可信请求主体时保持冷缓存，不扫描租户或清理旧键。
        if (UserContext.currentOrNull() == null) {
            return;
        }
        this.warmFromDatabase();
    }

    /**
     * 查询全部可用字典缓存数据。
     * 按字典来源遍历主项并组织有序的编码映射。
     *
     * @return 字典编码到明细键值的映射
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public Map<String, LinkedHashMap<String, String>> selectDict() {
        Map<String, LinkedHashMap<String, String>> result = new LinkedHashMap<>();
        inventory(null).forEach((owner, dicts) -> dicts.forEach(dict ->
                result.put(dict.getCode(), businessAccess.completeItems(owner, dict.getId()))));
        return result;
    }

    /**
     * 从缓存获取全部字典。
     * 汇集当前用户可读的系统和业务字典供本地展示。
     *
     * @return 字典缓存
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public Map<String, LinkedHashMap<String, String>> fetchDicts() {
        Map<String, LinkedHashMap<String, String>> result = new LinkedHashMap<>();
        // 数据库清单先于任何缓存命中，部分预热不能冒充完整集合。
        inventory(null).forEach((owner, dicts) -> dicts.forEach(dict ->
                result.put(dict.getCode(), cachedValues(owner, dict))));
        return result;
    }

    /**
     * 在独立只读一致性事务中读取完整投影，避免旧缓存回填影响条件同步。
     * 从同一数据投影生成返回内容与条件请求标识。
     */
    @TenantSchema
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public DictSnapshot snapshot() {
        return businessAccess.snapshotProjection();
    }

    /**
     * 查询指定类型字典缓存。
     * 按类型定位可见来源并返回编码到名称的对应关系。
     *
     * @param type 字典编码
     * @return 明细提交值和显示文本映射
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public Map<String, String> queryDict(String type) {
        // 未指定字典类型时返回空映射
        if (!StringUtils.hasText(type)) {
            return Collections.emptyMap();
        }
        Map<Owner, List<DictEntity>> matches = inventory(type);

        // 逐一检查不同来源的字典匹配结果
        for (Map.Entry<Owner, List<DictEntity>> entry : matches.entrySet()) {
            // 存在对应字典时读取其所属来源的缓存
            if (!entry.getValue().isEmpty()) {
                return cachedValues(entry.getKey(), entry.getValue().getFirst());
            }
        }
        return Collections.emptyMap();
    }

    /**
     * 查询字典详情。
     * 根据指定条件读取主项及明细，附带只读状态。
     *
     * @param bo 查询参数
     * @return 字典详情
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public DictViewVo getDict(DictAoeBo bo) {
        boolean writable = businessAccess.businessWritable();
        businessAccess.validateCategory(bo == null ? null : bo.getCategory());

        // 按编号或编码至少提供一种字典定位条件
        if (bo == null || (bo.getId() == null && !StringUtils.hasText(bo.getCode()))) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return null;
        }
        List<DictViewVo> matches = new ArrayList<>();

        // 在当前身份允许的各个来源查找字典
        for (Owner owner : businessAccess.sources()) {
            // 跳过不符合指定分类的字典来源
            if (bo.getCategory() != null && !owner.category().equals(bo.getCategory())) {
                continue;
            }
            businessAccess.inSource(owner, () -> {
                List<DictEntity> entities = mapper.selectVisible(owner.schema(), new LambdaQueryWrapper<DictEntity>()
                        .eq(DictEntity::getDeleted, 0).eq(DictEntity::getCategory, owner.category())
                        .eq(bo.getId() != null, DictEntity::getId, bo.getId())
                        .eq(bo.getId() == null, DictEntity::getCode, bo.getCode()));

                // 收集匹配的字典主项以识别跨来源冲突
                for (DictEntity entity : entities) {
                    DictViewVo view = toVo(entity, listItems(entity.getId(), owner.schema()));
                    view.setReadOnly(businessAccess.readOnly(entity, writable));
                    matches.add(view);
                }
                return null;
            });
        }

        // 所有可读来源都未命中时提示字典不存在
        if (matches.isEmpty()) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }

        // 多个字典同时命中时拒绝猜测目标记录
        if (matches.size() != 1) {
            throw new IllegalArgumentException("字典来源不明确，必须指定category");
        }
        return matches.getFirst();
    }

    /**
     * 查询字典主表列表。
     * 按当前用户可见范围返回已分类的主字典。
     *
     * @return 字典列表
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public List<DictViewVo> listDict() {
        return this.listWithCapability().data();
    }

    /**
     * 同一次只读事务中构造空集合亦有效的维护能力及原平数组。
     * 同时计算业务字典写权限与每一行的只读状态。
     */
    @Transactional(readOnly = true)
    @TenantSchema
    public Listing listWithCapability() {
        boolean writable = businessAccess.businessWritable();
        businessAccess.requireClassifiedList();
        List<DictViewVo> views = new ArrayList<>();

        // 在当前身份允许的各个来源查找字典
        for (Owner owner : businessAccess.sources()) {
            businessAccess.inSource(owner, () -> {
                List<DictEntity> entities = mapper.selectVisible(owner.schema(), new LambdaQueryWrapper<DictEntity>()
                        .eq(DictEntity::getDeleted, 0).eq(DictEntity::getCategory, owner.category())
                        .orderByAsc(DictEntity::getSort).orderByAsc(DictEntity::getId));

                // 逐项计算字典的展示信息及只读状态
                for (DictEntity entity : entities) {
                    DictViewVo view = toVo(entity, listItems(entity.getId(), owner.schema()));
                    view.setReadOnly(businessAccess.readOnly(entity, writable));
                    views.add(view);
                }
                return null;
            });
        }
        return new Listing(views, writable);
    }

    /**
     * 将可见字典清单和当前用户的业务字典维护资格一并返回。
     */
    public record Listing(
            // 当前身份可访问的字典清单
            List<DictViewVo> data,
            // 当前身份是否允许维护业务字典
            boolean businessWritable) {
    }

    /**
     * 校验字典值是否属于指定字典。
     * 确认非空选项值属于指定类型的有效编码集合。
     *
     * @param type 字典编码
     * @param value 字典提交值
     * @return true 表示存在且可用
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public boolean validateItem(String type, String value) {
        return StringUtils.hasText(type) && StringUtils.hasText(value) && queryDict(type).containsKey(value);
    }

    /**
     * 删除字典。
     * 先校验维护资格与只读保护，再处理主项和关联明细。
     *
     * @param id 字典 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @TenantSchema
    public void delDict(Long id) {
        businessAccess.requireWrite("POST", "/sys/dictionary/del/" + id);

        // 未指定有效字典编号时不执行删除
        if (id == null || id == 0L) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return;
        }

        DictItemSnapshot.Snapshot snapshot = this.itemSnapshot.load(id);
        DictEntity entity = snapshot.main();

        // 待删除字典不存在时终止操作
        if (entity == null) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return;
        }
        ensureDictEditable(entity);

        // 存在只读明细时禁止整组删除
        if (snapshot.items().stream().anyMatch(item -> item.getFrozen() == FrozenEnumm.READ_ONLY)) {
            SysCodes.READ_ONLY_RECORD.newException();
        }

        // 逐项处理被删除字典下的明细
        for (DictItemEntity item : listItems(id)) {
            audit(item, false);
            requireChanged(dictItemMapper.deletePrivate(businessAccess.businessOwner().schema(), item, revision(item)));
        }
        audit(entity, false);
        requireChanged(mapper.deletePrivate(businessAccess.businessOwner().schema(),
                    entity, revision(entity)));
        this.reloadTypesAfterCommit(Collections.singleton(entity.getCode()));
    }

    /**
     * 新增或编辑字典。
     * 检查资源权限、分类和编码冲突，再按差异写入明细。
     *
     * @param bo 字典参数
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @TenantSchema
    public void edit(DictAoeBo bo) {
        businessAccess.requireWrite("POST", "/sys/dictionary/edit");
        businessAccess.validateCategory(bo == null ? null : bo.getCategory());

        // 禁止通过维护入口新增或改写系统分类
        if (bo != null && bo.getCategory() != null && !DictBusinessAccess.BUSINESS.equals(bo.getCategory())) {
            CommonCodes.PERMISSION_DENY.newException();
        }

        // 保存前要求提供字典编码和名称
        if (bo == null || !StringUtils.hasText(bo.getCode()) || !StringUtils.hasText(bo.getName())) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return;
        }
        this.ensureUniqueDictCode(bo.getId(), bo.getCode());
        businessAccess.ensureCodeAvailable(bo.getId(), bo.getCode());
        this.ensureUniqueLineCode(bo.getLines());

        boolean isInsert = bo.getId() == null || bo.getId() == 0L;
        DictEntity oldEntity = null;
        List<DictItemEntity> oldItems = Collections.emptyList();

        // 编辑时先加载原字典及明细快照
        if (!isInsert) {
            DictItemSnapshot.Snapshot snapshot = this.itemSnapshot.load(bo.getId());
            oldEntity = snapshot.main();
            // 普通行仍取原可见范围；完整性旁路只补入保护行，不能接纳外scope普通行ID。
            Map<Long, DictItemEntity> visibleItems = this.listItems(bo.getId()).stream()
                    .collect(Collectors.toMap(DictItemEntity::getId, Function.identity()));
            snapshot.items().forEach(item -> visibleItems.put(item.getId(), item));
            oldItems = List.copyOf(visibleItems.values());

            // 原字典已不存在时拒绝继续编辑
            if (oldEntity == null) {
                SysCodes.RECORD_NOT_FOUND.newException();
                return;
            }
            ensureDictEditable(oldEntity);

            // 版本不符时阻止覆盖他人的字典变更
            if (bo.getRevision() != null && bo.getRevision() != revision(oldEntity)) {
                throw new IllegalStateException("字典版本冲突");
            }
        }

        ensureWritableFrozen(bo.getFrozen());
        validateItems(bo.getLines(), oldItems);
        DictEntity entity = this.toEntity(bo, oldEntity);
        entity.setCategory(DictBusinessAccess.BUSINESS);
        audit(entity, isInsert);

        // 新增字典时分配独立的主项编号
        if (isInsert) {
            entity.setId(IdWorker.getId());
            requireChanged(this.mapper.insertPrivate(businessAccess.businessOwner().schema(), entity));
        } else {
            requireChanged(this.mapper.updatePrivate(businessAccess.businessOwner().schema(),
                    entity, revision(oldEntity)));
        }
        this.diffSaveItems(entity.getId(), bo.getLines(), oldItems);

        Set<String> affectedTypes = new HashSet<>();
        affectedTypes.add(entity.getCode());

        // 改名或换码后同时失效旧编码对应的缓存
        if (oldEntity != null) {
            affectedTypes.add(oldEntity.getCode());
        }
        this.reloadTypesAfterCommit(affectedTypes);
    }

    /**
     * 校验字典编码是否重复。
     * 按来源和当前主项标识识别其他字典的同名编码。
     *
     * @param bo 字典参数
     * @return true 表示重复
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public boolean checkUnique(DictAoeBo bo) {
        // 缺少编码时不能通过字典唯一性校验
        if (bo == null || !StringUtils.hasText(bo.getCode())) {
            return false;
        }
        businessAccess.validateCategory(bo.getCategory());
        return businessAccess.codeExists(bo.getId(), bo.getCode());
    }

    /**
     * 初始化指定字典缓存。
     * 从有效数据来源加载业务所需的字典条目。
     *
     * @param dictMap 字典缓存
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public void init(Map<String, LinkedHashMap<String, String>> dictMap) {
        // 外部Map不能绕过实际来源核验或写入共享标签缓存。
        this.warmFromDatabase();
    }

    /**
     * 重载全部字典缓存。
     * 从数据库重新装载当前有效的字典映射。
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public void reload() {
        this.init();
    }

    /**
     * 重载指定字典缓存。
     * 从数据库重新装载当前有效的字典映射。
     *
     * @param dictMap 字典缓存
     */
    @Override
    @TenantSchema
    @Transactional(readOnly = true)
    public void reload(Map<String, LinkedHashMap<String, String>> dictMap) {
        this.warmFromDatabase();
    }

    /**
     * 切换字典锁定状态。
     * 校验维护权限并排除禁止更改的字典。
     *
     * @param ids 字典 ID 集合
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @TenantSchema
    public void switchFrozen(SingleArray<Long> ids) {
        businessAccess.requireWrite("POST", "/sys/dictionary/switch");

        // 未选中字典时不执行状态切换
        if (ids == null || CollectionUtils.isEmpty(ids.getParam())) {
            SysCodes.RECORD_NOT_FOUND.newException();
            return;
        }

        // 整批字典编号必须有效后才能修改状态
        if (ids.getParam().stream().anyMatch(id -> id == null || id <= 0L)) {
            SysCodes.RECORD_NOT_FOUND.newException();
        }
        Set<String> affectedTypes = new HashSet<>();
        List<DictEntity> targets = this.sanitizeIds(ids.getParam()).stream().map(id -> {
            List<DictEntity> found = this.mapper.selectVisible(businessAccess.businessOwner().schema(),
                    new LambdaQueryWrapper<DictEntity>()
                    .eq(DictEntity::getId, id).eq(DictEntity::getDeleted, 0)
                    .eq(DictEntity::getCategory, DictBusinessAccess.BUSINESS).last("FOR UPDATE"));
            DictEntity entity = found.isEmpty() ? null : found.getFirst();

            // 任一目标字典不存在时阻止批量变更
            if (entity == null) {
                SysCodes.RECORD_NOT_FOUND.newException();
            }
            ensureDictEditable(entity);
            return entity;
        }).collect(Collectors.toList());

        // 逐项更新通过校验的字典状态
        for (DictEntity entity : targets) {
            Long id = entity.getId();
            FrozenEnumm target = entity.getFrozen() == FrozenEnumm.FROZEN
                    ? FrozenEnumm.UN_FROZEN
                    : FrozenEnumm.FROZEN;
            int expectedRevision = revision(entity);
            entity.setFrozen(target);
            audit(entity, false);
            requireChanged(this.mapper.updatePrivate(businessAccess.businessOwner().schema(),
                    entity, expectedRevision));
            affectedTypes.add(entity.getCode());
        }
        this.reloadTypesAfterCommit(affectedTypes);
    }

    /**
     * 检查主字典能否变更。
     * 拒绝系统字典及内置只读记录。
     */
    private void ensureDictEditable(DictEntity entity) {
        businessAccess.requireBusiness(entity);

        // 禁止修改只读字典
        if (entity.getFrozen() == FrozenEnumm.READ_ONLY) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 准备主项存储数据。
     * 转换维护参数并按新增或编辑场景补齐受控字段。
     */
    private DictEntity toEntity(DictAoeBo bo, DictEntity oldEntity) {
        DictEntity entity = this.convert.boToEntity(bo);
        entity.setType(!StringUtils.hasText(bo.getType()) ? bo.getCode() : bo.getType());

        // 转换时保留原有只读标记，避免客户端解除保护
        if (oldEntity != null && oldEntity.getFrozen() == FrozenEnumm.READ_ONLY) {
            entity.setFrozen(FrozenEnumm.READ_ONLY);
        }
        return entity;
    }

    /**
     * 按差异保存字典明细。
     * 比对已有和提交的明细标识，分别处理新增、修改与移除。
     */
    private void diffSaveItems(Long mainId, List<DictLineBo> lines, List<DictItemEntity> oldItems) {
        List<DictLineBo> safeLines = lines == null ? Collections.emptyList() : lines;
        Map<Long, DictItemEntity> oldItemMap = oldItems.stream()
                .collect(Collectors.toMap(DictItemEntity::getId, Function.identity()));
        Set<Long> keepIds = new HashSet<>();
        double defaultSort = 1D;

        // 逐项比对提交明细与已有字典项
        for (DictLineBo line : safeLines) {
            // 原有只读明细保持不变并排除在删除范围外
            if (line.getId() != null && oldItemMap.get(line.getId()).getFrozen() == FrozenEnumm.READ_ONLY) {
                keepIds.add(line.getId());
                defaultSort++;
                continue;
            }

            // 跳过没有有效编码或显示值的明细
            if (line == null || !StringUtils.hasText(line.getKeyName()) || !StringUtils.hasText(line.getKeyValue())) {
                continue;
            }
            DictItemEntity item = this.convert.lineBoToEntity(line);
            item.setMainId(mainId);
            item.setSort(line.getOrders() == null ? defaultSort : line.getOrders());
            defaultSort++;

            // 匹配已有编号时沿用原明细身份和状态
            if (line.getId() != null && oldItemMap.containsKey(line.getId())) {
                item.setId(line.getId());
                DictItemEntity oldItem = oldItemMap.get(line.getId());

                // 保留数据库原有的只读保护
                if (oldItem.getFrozen() == FrozenEnumm.READ_ONLY) {
                    item.setFrozen(FrozenEnumm.READ_ONLY);
                }
                audit(item, false);
                requireChanged(this.dictItemMapper.updatePrivate(businessAccess.businessOwner().schema(),
                        item, revision(oldItem)));
                keepIds.add(line.getId());
                continue;
            }
            item.setId(IdWorker.getId());
            audit(item, true);
            requireChanged(this.dictItemMapper.insertPrivate(businessAccess.businessOwner().schema(), item));
            keepIds.add(item.getId());
        }

        // 对照原始明细编号找出本次移除的项目
        for (Long oldId : oldItemMap.keySet()) {
            // 仅删除本次未保留的旧明细
            if (!keepIds.contains(oldId)) {
                DictItemEntity oldItem = oldItemMap.get(oldId);
                audit(oldItem, false);
                requireChanged(this.dictItemMapper.deletePrivate(businessAccess.businessOwner().schema(),
                        oldItem, revision(oldItem)));
            }
        }
    }

    /**
     * 完整预检先于主表写入，保护行遗漏或晚出现的非法行均拒绝整批。
     * 对照原有记录检查归属、编码和只读项是否被篡改。
     */
    private void validateItems(List<DictLineBo> lines, List<DictItemEntity> oldItems) {
        Map<Long, DictItemEntity> oldMap = oldItems.stream()
                .collect(Collectors.toMap(DictItemEntity::getId, Function.identity()));
        Set<Long> seen = new HashSet<>();

        // 逐行核对提交的字典明细及归属
        for (DictLineBo line : lines == null ? Collections.<DictLineBo>emptyList() : lines) {
            // 明细缺少编码或显示文字时拒绝整批保存
            if (line == null || !StringUtils.hasText(line.getKeyName()) || !StringUtils.hasText(line.getKeyValue())) {
                SysCodes.RECORD_NOT_FOUND.newException();
            }
            DictItemEntity old = line.getId() == null ? null : oldMap.get(line.getId());

            // 拒绝引用其他字典的明细或重复提交相同编号
            if (line.getId() != null && (old == null || !seen.add(line.getId()))) {
                SysCodes.RECORD_NOT_FOUND.newException();
            }

            // 对已有只读明细核对原始字段
            if (old != null && old.getFrozen() == FrozenEnumm.READ_ONLY) {
                // 只读明细内容有变化时拒绝保存
                if (!Objects.equals(line.getKeyName(), old.getDCode())
                        || !Objects.equals(line.getKeyValue(), old.getDValue())
                        || !Objects.equals(line.getRemark(), old.getRemark())
                        || line.getOrders() != null && Double.compare(line.getOrders(), old.getSort()) != 0
                        || line.getFrozen() != null && !FrozenEnumm.READ_ONLY.getCode().equals(line.getFrozen())) {
                    SysCodes.READ_ONLY_RECORD.newException();
                }
            } else {
                ensureWritableFrozen(line.getFrozen());
            }
        }

        // 禁止通过省略只读明细将其删除
        if (oldItems.stream().anyMatch(item -> item.getFrozen() == FrozenEnumm.READ_ONLY
                && !seen.contains(item.getId()))) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 限制可写状态。
     * 阻止普通维护操作设置受保护的只读状态。
     */
    private void ensureWritableFrozen(Integer frozen) {
        // 维护请求只能设置正常或冻结状态
        if (frozen != null && !FrozenEnumm.UN_FROZEN.getCode().equals(frozen)
                && !FrozenEnumm.FROZEN.getCode().equals(frozen)) {
            SysCodes.READ_ONLY_RECORD.newException();
        }
    }

    /**
     * 确保主字典编码可用。
     * 排除自身后检测现有同编码记录。
     */
    private void ensureUniqueDictCode(Long id, String code) {
        // 阻止保存重复的字典编码
        if (this.checkUnique(this.buildUniqueBo(id, code))) {
            SysCodes.DICT_CODE_EXISTS.newException();
        }
    }

    /**
     * 构建编码查重条件。
     * 保留当前主键及目标编码用于区分自身与重复项。
     */
    private DictAoeBo buildUniqueBo(Long id, String code) {
        DictAoeBo bo = new DictAoeBo();
        bo.setId(id);
        bo.setCode(code);
        return bo;
    }

    /**
     * 检查明细编码重复。
     * 阻止同一主字典下出现多条相同编码。
     */
    private void ensureUniqueLineCode(List<DictLineBo> lines) {
        // 没有明细时无需校验编码重复
        if (CollectionUtils.isEmpty(lines)) {
            return;
        }
        Set<String> codes = new HashSet<>();

        // 在同一字典内逐项检查明细编码
        for (DictLineBo line : lines) {
            // 跳过未提供编码的行，交由必填校验处理
            if (line == null || !StringUtils.hasText(line.getKeyName())) {
                continue;
            }

            // 同一字典内明细编码必须唯一
            if (!codes.add(line.getKeyName())) {
                SysCodes.DICT_CODE_EXISTS.newException();
            }
        }
    }

    /**
     * 加载字典明细。
     * 按主项编号读取所属条目并保持展示顺序。
     */
    private List<DictItemEntity> listItems(Long mainId) {
        return listItems(mainId, businessAccess.businessOwner().schema());
    }

    /**
     * 加载字典明细。
     * 按主项编号读取所属条目并保持展示顺序。
     */
    private List<DictItemEntity> listItems(Long mainId, String schema) {
        // 缺少字典主项时不读取明细
        if (mainId == null) {
            return Collections.emptyList();
        }
        return this.dictItemMapper.selectVisible(schema, new LambdaQueryWrapper<DictItemEntity>()
                .eq(DictItemEntity::getDeleted, 0)
                .eq(DictItemEntity::getMainId, mainId)
                .orderByAsc(DictItemEntity::getSort)
                .orderByAsc(DictItemEntity::getId));
    }

    /**
     * 组装字典维护视图。
     * 转换字典信息并附加可见明细和只读标记。
     */
    private DictViewVo toVo(DictEntity entity, List<DictItemEntity> items) {
        DictViewVo vo = this.convert.entityToVo(entity);
        vo.setLines(this.convert.lineEntityToVo(items));
        return vo;
    }



    /**
     * 整理字典操作范围。
     * 过滤无效或重复编号，避免重复更新。
     */
    private Set<Long> sanitizeIds(Set<Long> ids) {
        // 没有待处理编号时返回空集合
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptySet();
        }
        return ids.stream()
                .filter(id -> id != null && id > 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 在事务成功后失效字典缓存。
     * 按当前业务来源收集变更前后的编码，提交后定向清理。
     */
    private void reloadTypesAfterCommit(Set<String> types) {
        Set<String> safeTypes = types.stream().filter(StringUtils::hasText).collect(Collectors.toSet());
        Owner owner = businessAccess.businessOwner();

        // 仅在支持提交回调的事务中安排缓存刷新
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("字典写入缺少提交同步事务");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 处理事务提交后的通知。
             * 仅在数据提交成功后执行依赖最新状态的缓存或事件操作。
             */
            @Override
            public void afterCommit() {
                // 仅失效，避免旧事务快照晚回调覆盖较新提交的数据。
                safeTypes.forEach(code -> dictCacheHelper.remove(owner, code));
            }
        });
        this.eventPublisher.publishEvent(ClientVersionChanges.dictionary());
    }



    /**
     * 完整清单冲突先拒绝，再接触缓存；关联主明细始终在同一来源内完成。
     * 逐来源核验分类和编码冲突，避免不同字典互相覆盖。
     */
    private Map<Owner, List<DictEntity>> inventory(String code) {
        businessAccess.requireClassifiedList();
        Map<Owner, List<DictEntity>> result = new LinkedHashMap<>();
        Set<String> codes = new HashSet<>();

        // 在当前身份允许的各个来源查找字典
        for (Owner owner : businessAccess.sources()) {
            List<DictEntity> dicts = businessAccess.completeDicts(owner, code);

            // 汇总所有可读来源的字典编码
            for (DictEntity dict : dicts) {
                // 字典缺少编码或来源之间编码冲突时停止汇总
                if (!StringUtils.hasText(dict.getCode()) || !codes.add(dict.getCode())) {
                    throw new DictSourceException();
                }
            }
            result.put(owner, dicts.stream().filter(dict -> dict.getFrozen() != FrozenEnumm.FROZEN).toList());
        }
        return result;
    }

    /**
     * 读取字典缓存映射。
     * 按来源和类型定位条目，必要时从数据源补齐。
     */
    private LinkedHashMap<String, String> cachedValues(Owner owner, DictEntity dict) {
        // 参与外层写事务时必须读取自己的修改，且不得把未提交值发布到共享缓存。
        if (!TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            return businessAccess.completeItems(owner, dict.getId());
        }
        Map<String, String> cached = dictCacheHelper.get(owner, dict.getCode());

        // 命中缓存时返回副本，防止调用方修改共享映射
        if (cached != null) {
            return new LinkedHashMap<>(cached);
        }
        LinkedHashMap<String, String> items = businessAccess.completeItems(owner, dict.getId());
        dictCacheHelper.cachePut(owner, dict.getCode(), items);
        return items;
    }

    /**
     * 重载使用数据库权威清单与值；外层写事务不发布未提交内容。
     * 读取有效主项与明细并写入各来源对应的缓存。
     */
    private void warmFromDatabase() {
        inventory(null).forEach((owner, dicts) -> dicts.forEach(dict -> {
            LinkedHashMap<String, String> items = businessAccess.completeItems(owner, dict.getId());

            // 只读事务加载的稳定数据才允许写入缓存
            if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
                dictCacheHelper.cachePut(owner, dict.getCode(), items);
            }
        }));
    }

    /**
     * 获取乐观锁版本。
     * 没有历史版本时按初始版本计算。
     */
    private int revision(StdEntity entity) {
        return entity.getRevision() == null ? 0 : entity.getRevision();
    }

    /**
     * 确认写入确实生效。
     * 依据受影响行数发现失效数据或并发更新冲突。
     */
    private void requireChanged(int count) {
        // 写入行数不为一时拒绝继续，防止并发覆盖
        if (count != 1) {
            throw new IllegalStateException("字典版本或数据权限冲突");
        }
    }

    /**
     * 自定义列SQL显式保留服务端审计，不接受前端审计值。
     * 用当前操作人及系统时间填写创建或修改信息。
     */
    private void audit(StdEntity entity, boolean insert) {
        long userId = UserContext.getUserId();
        String name = UserContext.getUserName();
        LocalDateTime now = LocalDateTime.now();

        // 新增字典时记录创建身份和时间
        if (insert) {
            entity.setCreateId(userId);
            entity.setCreateBy(name);
            entity.setUtcCreate(now);
            entity.setRevision(0);
            entity.setDeleted(0);
        }
        entity.setModifyId(userId);
        entity.setModifyBy(name);
        entity.setUtcModify(now);

        // 未指定状态的字典默认启用
        if (entity.getFrozen() == null) {
            entity.setFrozen(FrozenEnumm.UN_FROZEN);
        }

        // 未提供排序值时使用默认顺序
        if (entity.getSort() == null) {
            entity.setSort(0D);
        }
    }
}

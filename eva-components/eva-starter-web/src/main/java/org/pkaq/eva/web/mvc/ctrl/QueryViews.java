package org.pkaq.eva.web.mvc.ctrl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 统一转换通用控制器的查询结果。
 * 仅返回业务显式选择的视图，缺少映射时不携带实体或分页信息。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class QueryViews {

    /**
     * 转换单条记录。
     * 未命中时保持空结果，不调用业务转换器。
     */
    static <E> Vo one(E entity, Function<E, ? extends Vo> mapper) {
        return null == mapper || null == entity ? null : mapper.apply(entity);
    }

    /**
     * 转换列表或树根节点。
     * 关联明细及子节点的字段范围由业务映射决定。
     */
    static <E> List<? extends Vo> list(List<E> rows, Function<E, ? extends Vo> mapper) {
        return null == mapper || null == rows ? null : rows.stream().map(mapper).toList();
    }

    /**
     * 转换分页记录。
     * 显式提供映射时保留原始页码、每页条数及总数，避免修改持久化层的分页对象。
     */
    static <E> PageVo<Vo> page(IPage<E> page, Function<E, ? extends Vo> mapper) {
        // 未声明可见字段时，空页和非空页均不返回业务数据。
        if (null == mapper || null == page) {
            return null;
        }

        PageVo<Vo> result = new PageVo<>();
        result.setCurrent(page.getCurrent());
        result.setSize(page.getSize());
        result.setTotal(page.getTotal());
        result.setRecords(page.getRecords().stream().<Vo>map(mapper).toList());
        return result;
    }
}

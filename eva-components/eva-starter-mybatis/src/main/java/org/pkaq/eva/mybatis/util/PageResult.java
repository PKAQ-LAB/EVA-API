package org.pkaq.eva.mybatis.util;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;
import org.pkaq.eva.core.mvc.vo.PageVo;

/**
 * 自定义分页模型
 *
 * @author PKAQ
 */
@Setter
@Getter
public class PageResult<T> extends Page<T> {
    /**
     * 组装分页结果。
     * 把本页数据与分页元信息放入同一个返回对象。
     */
    public PageResult(long current, long size) {
        super(current, size, 0L);
    }

    /**
     * 映射分页结果。
     * 逐项转换mapper中的记录，汇总后返回。
     */
    public <R> PageVo<R> map(Function<? super T, ? extends R> mapper) {
        PageVo<R> result = new PageVo<>();
        result.setRecords(this.getRecords().stream().map(mapper).collect(Collectors.toList()));
        result.setTotal(this.getTotal());
        result.setCurrent(this.getCurrent());
        result.setSize(this.getSize());

        return result;
    }
}

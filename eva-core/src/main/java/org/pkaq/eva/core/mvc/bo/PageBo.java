package org.pkaq.eva.core.mvc.bo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 为列表请求提供页码和每页记录数。
 * @author PKAQ
 */
@Data
public class PageBo implements Bo {

    private static final int DEFAULT_PAGE_NO = 1;
    private static final int DEFAULT_PAGE_SIZE = 30;

    // 请求页码
    @NotNull(message = "页码不能为空")
    @Min(value = 1, message = "页码最小值为 1")
    private Integer pageNo;

    // 每页记录数
    @NotNull(message = "每页条数不能为空")
    @Min(value = 1, message = "每页条数最小值为 1")
    @Max(value = 100, message = "每页条数最大值为 100")
    private Integer pageSize;

    /**
     * 初始化分页业务参数。
     * 通过构造参数设置pageNo、pageSize，供实例后续使用。
     */
    public PageBo() {
        this.pageNo = DEFAULT_PAGE_NO;
        this.pageSize = DEFAULT_PAGE_SIZE;
    }
}

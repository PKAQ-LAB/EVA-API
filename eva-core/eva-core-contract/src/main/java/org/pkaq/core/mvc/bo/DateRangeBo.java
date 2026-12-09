package org.pkaq.core.mvc.bo;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;
import java.util.Date;

/**
 * 用于接收数组参数的虚拟对象
 *
 * @author S.PKAQ
 */
@Data
public class DateRangeBo implements Serializable {
    // 查询起始时间
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date begin;

    // 查询结束时间
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date end;
}

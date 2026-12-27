package org.pkaq.eva.core.properties;

import lombok.Data;

/**
 * 管理分页查询使用的默认参数。
 * @author PKAQ
 */
@Data
public class Page {
    // 默认分页条数
    private Integer size = 30;
}

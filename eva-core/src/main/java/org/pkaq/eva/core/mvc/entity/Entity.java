package org.pkaq.eva.core.mvc.entity;

import java.io.Serializable;

/**
 * Entity 基类
 *
 * @author PKAQ
 */
public interface Entity extends Serializable {
    /**
     * 提供实体的主键。
     * 由具体实体返回映射到主记录的唯一标识。
     */
    Long getId();
}

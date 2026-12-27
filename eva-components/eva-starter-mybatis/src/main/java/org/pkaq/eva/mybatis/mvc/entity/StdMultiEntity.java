package org.pkaq.eva.mybatis.mvc.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 实体类基类，用于存放公共属性
 *
 * @author PKAQ
 */
@Data
@EqualsAndHashCode(callSuper = false)
public abstract class StdMultiEntity<T> extends StdEntity {

    @TableField(exist = false)
    @Schema(description = "子表")
    private List<T> lines;
}

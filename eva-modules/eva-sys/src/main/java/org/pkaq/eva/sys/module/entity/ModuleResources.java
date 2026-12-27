package org.pkaq.eva.sys.module.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.eva.mybatis.mvc.entity.StdLineEntity;

/**
 * 模块管理
 *
 * @author : PKAQ
 */
@Data
@Alias("moduleResource")
@TableName("sys_module_resources")
@EqualsAndHashCode(callSuper = false)
public class ModuleResources extends StdLineEntity {

    // 模块资源编码
    private String code;

    // 前端操作key，清空时允许更新为NULL；不替代资源编码或HTTP权限
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String actionKey;

    // 资源说明
    private String resourceDesc;

    // 接口资源路径
    private String resourceUrl;

    // 接口资源类型
    private String resourceType;

    // 显示顺序
    private Double sort;

    // 是否已授权，仅用于角色资源查询
    @TableField(exist = false)
    private Integer checked;

    // 逻辑删除标记
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private long deleted;
}

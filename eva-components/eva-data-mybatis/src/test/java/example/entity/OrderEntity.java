package example.entity;

import org.apache.ibatis.type.Alias;

/**
 * 模拟宿主在独立业务包声明、由自定义 XML 引用的实体。
 */
@Alias("exampleOrder")
public class OrderEntity {
}

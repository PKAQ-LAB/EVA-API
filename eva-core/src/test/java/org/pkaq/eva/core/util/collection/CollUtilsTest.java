package org.pkaq.eva.core.util.collection;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.util.reflect.ReflectUtils;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对树节点和日志读取的继承字段及空值约定。
 */
class CollUtilsTest {
    /**
     * 验证不同类型的属性提取。
     * 保留已声明的空值，跳过空元素和没有指定字段的对象。
     */
    @Test
    void collectsInheritedValues() {
        var child = new Child();
        var items = Arrays.asList(child, new Object(), null, new Parent(), child);
        assertThat(CollUtils.getFieldValues(items, "name")).containsExactly("父级", null, "父级");
        assertThat(CollUtils.getFieldValues(items, "missing")).isEmpty();
        assertThat(ReflectUtils.getFieldValue(child, "name")).isEqualTo("父级");
        assertThat(ReflectUtils.getFieldValue(child, "missing")).isNull();
    }

    /**
     * 提供由子类继承的节点名称。
     */
    private static class Parent {
        // 父节点名称
        private String name;
    }

    /**
     * 模拟未重复声明父级名称的子节点。
     */
    private static class Child extends Parent {
        /**
         * 构造有名称的子节点。
         * 将名称保存在父类字段中以验证继承查找。
         */
        Child() {
            super.name = "父级";
        }
    }
}

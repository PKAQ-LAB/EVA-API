package org.pkaq.core.upload.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 判断当前部署是否使用本地目录存储文件。
 * @author PKAQ
 */
public class DirFileCondition implements Condition {
    /**
     * 检查是否匹配目录文件条件。
     * 根据当前上传配置判断是否启用对应存储实现。
     */
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return new DefaultNgCondition().matches(context, metadata) ||
                new FastDfsCondition().matches(context, metadata);
    }
}

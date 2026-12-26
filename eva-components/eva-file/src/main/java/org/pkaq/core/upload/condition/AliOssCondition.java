package org.pkaq.core.upload.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * 文件上传启用条件，阿里云对象存储
 *
 * @author PKAQ
 */
public class AliOssCondition implements Condition {

    /**
     * 检查是否匹配AliOss条件。
     * 根据当前上传配置判断是否启用对应存储实现。
     */
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String cacheType = context.getEnvironment().getProperty("eva.file.type");
        return !StringUtils.hasText(cacheType) || "ali".equalsIgnoreCase(cacheType) || "aliyun".equalsIgnoreCase(cacheType);
    }
}

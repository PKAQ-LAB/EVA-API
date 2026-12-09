package org.pkaq.core.upload.condition;

import org.pkaq.core.util.StrUtils;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 文件上传启用条件， 默认使用 ng
 *
 * @author PKAQ
 */
public class DefaultNgCondition implements Condition {

    /**
     * 检查是否匹配默认Ng条件。
     * 根据当前上传配置判断是否启用对应存储实现。
     */
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String fileType = context.getEnvironment().getProperty("eva.file.type");
        return StrUtils.isBlank(fileType) || "ng".equalsIgnoreCase(fileType) || "nginx".equalsIgnoreCase(fileType);
    }
}

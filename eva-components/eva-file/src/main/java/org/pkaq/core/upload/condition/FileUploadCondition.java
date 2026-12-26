package org.pkaq.core.upload.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 控制通用上传接口的启用范围，避免对象存储同时启用本地文件服务。
 */
public class FileUploadCondition implements Condition {
    /**
     * 选择支持临时上传的文件服务。
     * 保持原有目录模式的条件，仅对显式选择 RustFS 的宿主增加上传入口。
     */
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return new DefaultNgCondition().matches(context, metadata)
                || "rustfs".equalsIgnoreCase(context.getEnvironment().getProperty("eva.file.type"));
    }
}

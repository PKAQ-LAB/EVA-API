package org.pkaq.eva.core.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 绑定不依赖 Web、账号或存储实现的通用选项。
 */
@Data
@Component
@ConfigurationProperties(prefix = "eva")
public class CoreProperties {
    // 是否开启国际化
    private boolean i18n;

    // 通用分页参数
    private Page page = new Page();
}

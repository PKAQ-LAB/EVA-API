package org.pkaq.eva.sys.config;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * swagger配置类
 *
 * @author PKAQ
 */
@Configuration
@Profile({"!prod"})
public class SysApiConfiguration {
    /**
     * 注册系统管理接口文档分组。
     * 按系统模块的接口范围组织对外文档。
     */
    @Bean
    public GroupedOpenApi sysApiGroup() {
        return GroupedOpenApi.builder()
                .group("系统管理")
                .pathsToMatch("/sys/**")
                .build();
    }
}

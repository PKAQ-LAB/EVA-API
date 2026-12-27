package org.pkaq.eva.booter.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * swagger配置类
 *
 * @author PKAQ
 * @Profile()
 */
@Configuration
@Profile({"!prod"})
public class APIConfiguration {
    /**
     * 定制接口文档。
     * 在文档生成阶段统一处理接口元数据。
     */
    public OpenApiCustomizer openApiCustomiser() {
        var pi = new PathItem();
        pi.description("用户登录")
                .summary("概括")
                .post(new Operation()
                        .addParametersItem(new Parameter()
                                .in("body")
                                .required(true)
                                .schema(new StringSchema())
                                .description("用户名")
                                .name("account"))
                        .addParametersItem(new Parameter()
                                .in("body")
                                .required(true)
                                .schema(new JsonSchema())
                                .description("密码")
                                .name("password"))
                        .tags(List.of("用户登录")).operationId("login").summary("登录"));

        return openApi -> openApi.getPaths().addPathItem("/auth/login", pi);
    }

    /**
     * 认证接口分组。
     * 将认证相关接口归入单独的文档分组。
     */
    @Bean
    public GroupedOpenApi authApiGroup() {
        return GroupedOpenApi.builder()
                .group("访问中心")
                .pathsToMatch("/auth/**")
                .addOpenApiCustomizer(openApiCustomiser())
                .build();
    }

    /**
     * 监控接口分组。
     * 为运行监控端点建立独立的文档分组。
     */
    @Bean
    public GroupedOpenApi actuatorApiGroup() {
        return GroupedOpenApi.builder()
                .group("Actuator")
                .pathsToMatch("/actuator/**")
                .build();
    }

    /**
     * 全部接口分组。
     * 汇总接口文档可展示的全部端点。
     */
    @Bean
    public GroupedOpenApi allApiGroup() {
        return GroupedOpenApi.builder()
                .group("全部接口")
                .pathsToMatch("/**")
                .build();
    }
}

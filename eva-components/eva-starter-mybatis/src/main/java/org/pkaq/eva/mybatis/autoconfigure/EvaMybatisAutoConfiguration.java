package org.pkaq.eva.mybatis.autoconfigure;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusPropertiesCustomizer;
import java.util.Arrays;
import javax.sql.DataSource;
import org.apache.ibatis.annotations.Mapper;
import org.jspecify.annotations.Nullable;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.mapper.MapperScannerConfigurer;
import org.pkaq.eva.mybatis.config.MybatisMetaObjectHandler;
import org.pkaq.eva.mybatis.config.MybatisPlusConfig;
import org.pkaq.eva.mybatis.enums.UniversalEnumTypeHandler;
import org.pkaq.eva.mybatis.permission.PostScopeReadAspect;
import org.pkaq.eva.mybatis.tenant.CoreSchemaExecutor;
import org.pkaq.eva.mybatis.tenant.TargetTenantExecutor;
import org.pkaq.eva.mybatis.tenant.TenantSchemaRouter;
import org.pkaq.eva.mybatis.tenant.TenantSchemaTransactionalAspect;
import org.pkaq.eva.mybatis.tenant.TrustedTenantSchemaResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.util.StringUtils;

/**
 * 在 MyBatis-Plus 扫描前补充 EVA 数据访问组件、映射接口和实体别名。
 * 使用宿主的主数据源，未引入的业务模块无需额外配置。
 */
@AutoConfiguration(after = DataSourceAutoConfiguration.class, before = MybatisPlusAutoConfiguration.class)
@ConditionalOnSingleCandidate(DataSource.class)
@AutoConfigurationPackage(basePackages = "org.pkaq.eva")
@Import({MybatisPlusConfig.class, MybatisMetaObjectHandler.class, PostScopeReadAspect.class,
        TrustedTenantSchemaResolver.class, TenantSchemaRouter.class, TenantSchemaTransactionalAspect.class,
        CoreSchemaExecutor.class, TargetTenantExecutor.class})
public class EvaMybatisAutoConfiguration {
    // 框架各业务模块的实体包。
    private static final String ALIASES = "org.pkaq.eva.**.entity";

    // 框架各模块共用的 XML 目录。
    private static final String MAPPERS = "classpath*:/mapper/*.xml";

    /**
     * 补齐框架实体与映射文件位置。
     * 保留宿主指定的别名包和 XML 路径，默认递归路径已覆盖框架 XML 时不重复添加。
     */
    @Bean
    MybatisPlusPropertiesCustomizer evaMapperResources() {
        return properties -> {
            properties.setTypeAliasesPackage(addPackage(properties.getTypeAliasesPackage(), ALIASES));
            properties.setTypeHandlersPackage(addPackage(properties.getTypeHandlersPackage(),
                    UniversalEnumTypeHandler.class.getPackageName()));
            String[] locations = properties.getMapperLocations();

            // 宿主改用独立 XML 目录时仍需加载框架自带的 Mapper。
            if (Arrays.stream(locations).noneMatch(path -> MAPPERS.equals(path)
                    || "classpath*:/mapper/**/*.xml".equals(path))) {
                properties.setMapperLocations(StringUtils.addStringToArray(locations, MAPPERS));
            }
        };
    }

    /**
     * 为宿主的扫描路径补齐框架包。
     * 已经显式包含框架包时沿用原配置，避免重复扫描同一目录。
     */
    private static String addPackage(@Nullable String configured, String required) {
        // 未设置业务包时只启用框架默认值。
        if (!StringUtils.hasText(configured)) {
            return required;
        }
        String[] packages = StringUtils.tokenizeToStringArray(configured, ",; ");
        return Arrays.asList(packages).contains(required) ? configured : configured + "," + required;
    }

    /**
     * 兼容自行声明 MapperScan 的业务应用。
     * 此时 MyBatis-Plus 会跳过默认扫描，只为 EVA 补注册带 MyBatis 注解的接口。
     */
    @ConditionalOnBean(MapperScannerConfigurer.class)
    @MapperScan(basePackages = "org.pkaq.eva", annotationClass = Mapper.class)
    static class ExplicitMapperScan {
    }
}

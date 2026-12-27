package example;

import example.entity.OrderEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.mybatis.spring.mapper.MapperScannerConfigurer;
import org.pkaq.core.enums.FrozenEnumm;
import org.pkaq.core.mybatis.enums.UniversalEnumTypeHandler;
import org.pkaq.core.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.core.mybatis.mvc.mapper.StdTreeMapper;
import org.pkaq.core.mybatis.permission.PostScopeReadAspect;
import org.pkaq.core.mybatis.tenant.TenantSchemaRouter;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证业务根包在 EVA 之外的宿主可以只依赖框架自动装配。
 * 只模拟数据源元数据，Mapper 注册、映射文件和类型解析使用实际 MyBatis-Plus。
 */
class EvaMybatisAutoConfigurationTest {
    // 模拟提供主数据源的业务应用。
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(DataSource.class, this::dataSource);

    /**
     * 验证默认扫描同时发现业务和框架 Mapper。
     * 宿主仅启用自动配置，不声明 EVA 扫描范围或实体别名。
     */
    @Test
    void registersDefaultMappers() {
        runner.withUserConfiguration(Application.class).run(context -> {
            assertMappings(context);
            assertThat(context).hasSingleBean(MapperScannerConfigurer.class);
            assertThat(context).hasSingleBean(PostScopeReadAspect.class);
        });
    }

    /**
     * 验证宿主显式扫描时不会遗漏 EVA Mapper。
     * 保留业务 XML 目录和实体别名，同时补齐 EVA 通用映射。
     */
    @Test
    void keepsBusinessMappings() {
        runner.withUserConfiguration(CustomApplication.class)
                .withPropertyValues("mybatis-plus.type-aliases-package=example.entity",
                        "mybatis-plus.mapper-locations=classpath*:/business/*.xml")
                .run(context -> {
                    assertMappings(context);
                    var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
                    assertThat(configuration.getResultMap("business.detail").getType()).isEqualTo(OrderEntity.class);
                });
    }

    /**
     * 验证无 Web 任务可以单独使用数据访问组件。
     * 没有 Spring Web 注解时不启用控制器岗位读取切面。
     */
    @Test
    void supportsBackgroundTasks() {
        runner.withUserConfiguration(Application.class)
                .withClassLoader(new FilteredClassLoader("org.springframework.web"))
                .run(context -> {
                    assertMappings(context);
                    assertThat(context).doesNotHaveBean(PostScopeReadAspect.class);
                });
    }

    /**
     * 验证两类 Mapper 以及自动加载的通用映射。
     * 通过已注册的会话工厂检查实体别名、枚举处理器和框架 XML。
     */
    private void assertMappings(AssertableApplicationContext context) {
        assertThat(context).hasNotFailed().hasSingleBean(OrderMapper.class).hasSingleBean(StdTreeMapper.class)
                .hasSingleBean(TenantSchemaRouter.class);
        var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
        assertThat(configuration.hasResultMap("common.resultMap")).isTrue();
        assertThat(configuration.getTypeAliasRegistry().<Object>resolveAlias("StdTreeEntity"))
                .isEqualTo(StdTreeEntity.class);
        assertThat(configuration.getTypeHandlerRegistry().getTypeHandler(FrozenEnumm.class))
                .isInstanceOf(UniversalEnumTypeHandler.class);
    }

    /**
     * 提供测试使用的数据库类型。
     * 方言识别只读取连接元数据，不接入外部数据库。
     */
    private DataSource dataSource() {
        DataSource source = mock(DataSource.class, RETURNS_DEEP_STUBS);
        try {
            when(source.getConnection().getMetaData().getDatabaseProductName()).thenReturn("PostgreSQL");
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        }
        return source;
    }

    /**
     * 普通业务应用。
     */
    @EnableAutoConfiguration
    static class Application {
    }

    /**
     * 仅扫描业务 Mapper 的应用。
     */
    @EnableAutoConfiguration
    @MapperScan(basePackages = "example", annotationClass = Mapper.class)
    static class CustomApplication {
    }

    /**
     * 业务包内的独立 Mapper。
     */
    @Mapper
    interface OrderMapper {
    }

}

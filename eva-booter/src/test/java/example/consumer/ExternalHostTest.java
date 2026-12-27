package example.consumer;

import java.sql.SQLException;
import java.util.Locale;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.sys.role.entity.RoleEntity;
import org.pkaq.eva.sys.role.mapper.RoleMapper;
import org.pkaq.eva.sys.user.ctrl.AuthCtrl;
import org.pkaq.eva.web.filter.CachedBodyFilter;
import org.pkaq.eva.web.util.ResponseUtil;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 模拟业务根包独立的 Web 应用。
 * 对两种认证协议分别验证框架注册、宿主覆盖与国际化直出。
 */
class ExternalHostTest {

    /**
     * 验证宿主不声明任何框架扫描路径也能装配 EVA。
     * 隔离数据库和缓存，检查真实的安全链、角色映射和定制请求过滤器。
     */
    @Test
    void loadsFramework() throws SQLException {
        DataSource dataSource = mock(DataSource.class, RETURNS_DEEP_STUBS);
        when(dataSource.getConnection().getMetaData().getDatabaseProductName()).thenReturn("PostgreSQL");
        new WebApplicationContextRunner()
                .withUserConfiguration(Application.class)
                .withBean(DataSource.class, () -> dataSource)
                .withPropertyValues("spring.flyway.enabled=false", "spring.sql.init.mode=never",
                        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1",
                        "eva.resource-permission.enable=false", "eva.mode=standalone",
                        "eva.jwt.secret=only-for-isolated-test-context-not-a-real-key",
                        "eva.jwt.alpha-ttl=1800000", "eva.jwt.bravo-ttl=2592000000")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(AuthCtrl.class).hasSingleBean(EvaConfig.class)
                            .hasSingleBean(I18NHelper.class).hasSingleBean(RoleMapper.class)
                            .hasSingleBean(CachedBodyFilter.class).hasSingleBean(HostFilter.class);
                    assertThat(context.getBeansOfType(SecurityFilterChain.class)).isNotEmpty();
                    var config = context.getBean(SqlSessionFactory.class).getConfiguration();
                    assertThat(config.getTypeAliasRegistry().<Object>resolveAlias("role")).isEqualTo(RoleEntity.class);
                    assertThat(config.hasStatement(RoleMapper.class.getName() + ".selectByUserId")).isTrue();
                    var request = new MockHttpServletRequest(context.getServletContext());
                    context.getServletContext().setAttribute(
                            WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE,
                            context.getSourceApplicationContext());
                    request.addPreferredLocale(Locale.US);
                    var response = new MockHttpServletResponse();
                    ResponseUtil.write(request, response, Response.failure(AuthCodes.LOGIN_EXPIRED));
                    assertThat(response.getContentAsString()).contains("0x00200-00005")
                            .contains("your session has expired").doesNotContain(AuthCodes.LOGIN_EXPIRED.getMsg());
                });
    }

    /**
     * 宿主只扫描自己的根包。
     * 定制过滤器用于验证自动装配能够让位给业务实现。
     */
    @SpringBootApplication
    static class Application {
        /**
         * 注册业务请求过滤器。
         * 业务宿主只提供自己的实现即可覆盖框架默认行为。
         */
        @Bean
        HostFilter hostFilter() {
            return new HostFilter();
        }
    }

    /**
     * 代表业务方的请求包装逻辑。
     */
    static class HostFilter extends CachedBodyFilter {
    }
}

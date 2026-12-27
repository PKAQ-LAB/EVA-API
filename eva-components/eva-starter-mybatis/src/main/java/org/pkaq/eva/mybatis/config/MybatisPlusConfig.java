package org.pkaq.eva.mybatis.config;

import com.baomidou.mybatisplus.core.handlers.CompositeEnumTypeHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import java.util.Properties;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.apache.ibatis.mapping.VendorDatabaseIdProvider;
import org.pkaq.eva.access.properties.EvaConfig;
import org.pkaq.eva.mybatis.enums.UniversalEnumTypeHandler;
import org.pkaq.eva.mybatis.permission.PostScopeDataPermissionInterceptor;
import org.pkaq.eva.mybatis.tenant.TenantRoutingOrder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * mybatis plus 配置
 *
 * @author PKAQ
 */
@Configuration
@EnableTransactionManagement(order = TenantRoutingOrder.TRANSACTION)
@RequiredArgsConstructor
public class MybatisPlusConfig {
    // EVA 应用配置
    private final EvaConfig evaConfig;

    /**
     * 分页插件
     * 将分页、权限等查询拦截能力组装进 MyBatis 执行链。
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        CompositeEnumTypeHandler.setDefaultEnumTypeHandler(UniversalEnumTypeHandler.class);

        // 数据权限必须位于分页插件之前，保证总数查询和数据查询采用相同条件。
        if (evaConfig.getDataPermission().isEnable()) {
            interceptor.addInnerInterceptor(new PostScopeDataPermissionInterceptor(
                    new MybatisPlusDataPermissionHandler(evaConfig)));
        }

        //分页插件
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        // 乐观锁插件
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());


        return interceptor;
    }

    /**
     * 数据库配置
     * 根据连接的数据库产品选择对应的 SQL 方言标识。
     *
     * @return 配置
     */
    @Bean
    public DatabaseIdProvider getDatabaseIdProvider() {
        DatabaseIdProvider databaseIdProvider = new VendorDatabaseIdProvider();
        Properties properties = new Properties();
        properties.setProperty("Oracle", "oracle");
        properties.setProperty("MySQL", "mysql");
        properties.setProperty("Postgre", "postgre");
        databaseIdProvider.setProperties(properties);
        return databaseIdProvider;
    }
}

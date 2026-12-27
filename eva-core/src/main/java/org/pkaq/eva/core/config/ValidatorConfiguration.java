package org.pkaq.eva.core.config;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.hibernate.validator.HibernateValidator;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;


/**
 * hibernate validator参数校验配置
 *
 * @author PKAQ
 */
@Configuration
@RequiredArgsConstructor
public class ValidatorConfiguration {
    // 国际化消息源
    private final MessageSource messageSource;

    /**
     * 创建参数校验器。
     * 通过校验提供方构造项目统一的校验实例。
     */
    @Bean
    public Validator validator() {
        return Validation.byProvider(HibernateValidator.class)
                .configure()
                .failFast(true)
                .buildValidatorFactory()
                .getValidator();
    }

    /**
     * validator 国际化文案配置
     * 返回当前配置使用的校验器，供参数绑定时校验。
     */
    @Bean
    public LocalValidatorFactoryBean getValidator() {
        LocalValidatorFactoryBean bean = new LocalValidatorFactoryBean();
        bean.setValidationMessageSource(messageSource);
        return bean;
    }
}

package org.pkaq.core.util;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * 为非容器管理的调用方提供 Spring 应用上下文和组件访问。
 */
@Component
public class SpringUtils implements ApplicationContextAware {

    private static ApplicationContext context;

    /**
     * 读取实例。
     * 按请求的名称或类型从 Spring 上下文取出实例。
     */
    public static <T> T getBean(Class<T> clazz) {
        return context.getBean(clazz);
    }

    /**
     * 读取实例。
     * 按请求的名称或类型从 Spring 上下文取出实例。
     */
    public static Object getBean(String name) {
        return context.getBean(name);
    }

    /**
     * 设置应用上下文。
     * 保留容器引用供静态查找入口使用。
     */
    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        SpringUtils.context = applicationContext;
    }
}
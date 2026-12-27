package org.pkaq.eva.access.properties;

/**
 * 声明宿主或认证组件提供的完整访问配置。
 * 组件扫描时可在工厂方法注册前识别提供者，避免装配两份访问策略。
 */
public interface IEvaConfigProvider {
    /**
     * 创建应用实际使用的访问配置。
     * 扩展模块可返回自己的配置子类，并绑定同一份访问策略。
     */
    EvaConfig evaConfig();
}

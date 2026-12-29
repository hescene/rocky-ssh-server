package cn.syo.domain.common;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * @author syo
 * @description Spring容器访问组件
 * @date 2026-11-04 01:33
 */
@Slf4j
@Component
public class ApplicationContextVisitor {

    @Resource
    private ApplicationContext applicationContext;

    public synchronized <T> void registerBean(String beanName, Class<T> beanClass, T beanInstance) {
        DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory) applicationContext.getAutowireCapableBeanFactory();

        // 注册Bean
        BeanDefinitionBuilder beanDefinitionBuilder = BeanDefinitionBuilder.genericBeanDefinition(beanClass, () -> beanInstance);
        BeanDefinition beanDefinition = beanDefinitionBuilder.getRawBeanDefinition();
        beanDefinition.setScope(BeanDefinition.SCOPE_SINGLETON);

        // 如果Bean已存在，先移除
        if (beanFactory.containsBeanDefinition(beanName)) {
            beanFactory.removeBeanDefinition(beanName);
        }

        // 注册新的Bean
        beanFactory.registerBeanDefinition(beanName, beanDefinition);

        log.info("\uD83D\uDCDD 成功注册Bean: {}", beanName);
    }

    public  <T> T getBean(String beanName) {
        try {
            return (T) applicationContext.getBean(beanName);
        } catch (Exception e) {
            return null;
        }
    }

    public ApplicationContext getContainer() {
        return applicationContext;
    }

    // 与 registerBean 互斥：保存配置和丢弃过期装配可能同时移除同一个 Runner
    public synchronized boolean remove(String beanName) {
        ApplicationContext ctx = applicationContext;
        if (!(ctx instanceof ConfigurableApplicationContext cac)) {
            return false;
        }
        ConfigurableListableBeanFactory clbf = cac.getBeanFactory();
        if (!(clbf instanceof DefaultListableBeanFactory dlbf)) {
            throw new UnsupportedOperationException(
                    "需要 DefaultListableBeanFactory，当前是 " + clbf.getClass().getName());
        }

        boolean removed = false;

        // 1) 销毁单例：bean 本身 + FactoryBean 本体（&name）
        for (String n : List.of(beanName, "&" + beanName)) {
            if (dlbf.containsSingleton(n)) {
                dlbf.destroySingleton(n);        // 回调 @PreDestroy、destroy-method
                removed = true;
            }
        }

        // 2) 别名（bean 不存在时 getAliases 会抛异常，故用 try）
        try {
            for (String alias : dlbf.getAliases(beanName)) {
                dlbf.removeAlias(alias);
            }
        } catch (NoSuchBeanDefinitionException ignored) { }

        // 3) 定义
        if (dlbf.containsBeanDefinition(beanName)) {
            dlbf.removeBeanDefinition(beanName);
            removed = true;
        }

        // 4) 作用域 bean（prototype 的实例不归容器管，删不到）
        try {
            dlbf.destroyScopedBean(beanName);
        } catch (Exception ignored) { }

        return removed;
    }
}



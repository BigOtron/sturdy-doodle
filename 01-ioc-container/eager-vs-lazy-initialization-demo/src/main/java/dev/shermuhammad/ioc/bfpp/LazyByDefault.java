package dev.shermuhammad.ioc.bfpp;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;

/**
 * Makes every bean lazy unless its definition says otherwise. A simplified version of
 * Spring Boot's LazyInitializationBeanFactoryPostProcessor (spring.main.lazy-initialization=true).
 */
public class LazyByDefault implements BeanFactoryPostProcessor {
    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        for (String name : beanFactory.getBeanDefinitionNames()) {
            if (beanFactory.getBeanDefinition(name) instanceof AbstractBeanDefinition bd
                    && bd.getLazyInit() == null) {        // null = nobody decided; @Lazy(false) sets FALSE
                bd.setLazyInit(true);
            }
        }
    }
}

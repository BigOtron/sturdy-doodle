package dev.shermuhammad.ioc.bpp;

import org.springframework.beans.factory.config.SmartInstantiationAwareBeanPostProcessor;

/** Prints when the container hands out an early (not yet finished) reference to a bean. */
public class EarlyReferenceLogger implements SmartInstantiationAwareBeanPostProcessor {
    @Override
    public Object getEarlyBeanReference(Object bean, String beanName) {
        System.out.println("  >> early reference to '" + beanName + "' handed out (not finished yet)");
        return bean;
    }
}

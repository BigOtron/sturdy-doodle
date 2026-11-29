package dev.shermuhammad.ioc.bpp;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.config.BeanPostProcessor;

/** Prints the two BeanPostProcessor steps for the beans of section 8. */
public class LifecycleLogger implements BeanPostProcessor {
    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (beanName.equals("shop") || beanName.equals("warehouse")) {
            Log.event("BPP before-init: " + beanName);
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (beanName.equals("shop") || beanName.equals("warehouse")) {
            Log.event("BPP after-init:  " + beanName);
        }
        return bean;
    }
}

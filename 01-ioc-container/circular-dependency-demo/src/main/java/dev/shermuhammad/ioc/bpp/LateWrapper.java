package dev.shermuhammad.ioc.bpp;

import org.springframework.beans.factory.config.BeanPostProcessor;

/** Wraps "payment" only after initialization. It knows nothing about early references. */
public class LateWrapper implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (beanName.equals("payment")) {
            System.out.println("  LateWrapper: wrapping payment after init");
            return Proxies.audit(bean);
        }
        return bean;
    }
}

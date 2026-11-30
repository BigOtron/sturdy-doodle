package dev.shermuhammad.ioc.support;

import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanPostProcessor;

/** Prints both BeanPostProcessor callbacks for one bean name. Unordered, so it runs last. */
public class TracingPostProcessor implements BeanPostProcessor {

    private final String traced;

    public TracingPostProcessor(String traced) {
        this.traced = traced;
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (beanName.equals(traced)) {
            System.out.println("  BPP before init         " + bean);
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (beanName.equals(traced)) {
            System.out.println("  BPP after init          " + bean + "  (AOP proxy? " + AopUtils.isAopProxy(bean)
                    + ", class " + bean.getClass().getSimpleName() + ")");
        }
        return bean;
    }
}

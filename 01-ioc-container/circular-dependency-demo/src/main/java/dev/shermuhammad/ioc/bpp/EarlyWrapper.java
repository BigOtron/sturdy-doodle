package dev.shermuhammad.ioc.bpp;

import java.util.HashSet;
import java.util.Set;
import org.springframework.beans.factory.config.SmartInstantiationAwareBeanPostProcessor;

/**
 * Wraps "payment" and also handles early references, like Spring's AbstractAutoProxyCreator:
 * if another bean asked for payment early, the proxy is made then, and after init returns the
 * raw bean so the container keeps the early proxy.
 */
public class EarlyWrapper implements SmartInstantiationAwareBeanPostProcessor {
    private final Set<String> earlyProxied = new HashSet<>();

    @Override
    public Object getEarlyBeanReference(Object bean, String beanName) {
        if (beanName.equals("payment")) {
            System.out.println("  EarlyWrapper: early reference to payment requested, wrapping now");
            earlyProxied.add(beanName);
            return Proxies.audit(bean);
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (beanName.equals("payment")) {
            if (earlyProxied.contains(beanName)) {
                System.out.println("  EarlyWrapper: payment already wrapped early, returning raw bean");
                return bean;
            }
            System.out.println("  EarlyWrapper: wrapping payment after init");
            return Proxies.audit(bean);
        }
        return bean;
    }
}

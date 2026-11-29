package dev.shermuhammad.ioc.bpp;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;

/** Wraps a bean in a CGLIB proxy, the way @Transactional or @Async would. */
public final class Proxies {
    private Proxies() {}

    public static Object audit(Object target) {
        var pf = new ProxyFactory(target);
        pf.setProxyTargetClass(true);
        pf.addAdvice((MethodInterceptor) inv -> inv.proceed());
        return pf.getProxy();
    }

    public static boolean isProxy(Object o) {
        return AopUtils.isAopProxy(o);
    }
}

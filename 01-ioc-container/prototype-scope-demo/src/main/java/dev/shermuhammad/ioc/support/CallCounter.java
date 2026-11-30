package dev.shermuhammad.ioc.support;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;

import java.util.concurrent.atomic.AtomicInteger;

/** A singleton AOP interceptor shared by every proxied prototype. Prints calls to price(..). */
public class CallCounter implements MethodInterceptor {

    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        if (invocation.getMethod().getName().equals("price")) {
            System.out.println("  [callCounter] call #" + calls.incrementAndGet() + " -> " + invocation.getThis());
        }
        return invocation.proceed();
    }

    public int calls() {
        return calls.get();
    }
}

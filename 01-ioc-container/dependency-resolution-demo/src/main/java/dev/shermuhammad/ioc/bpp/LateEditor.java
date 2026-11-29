package dev.shermuhammad.ioc.bpp;

import dev.shermuhammad.ioc.beans.Greeter;
import org.springframework.beans.factory.config.BeanPostProcessor;

// Runs on each bean *after* its constructor. Too late to change constructor args;
// it can only call methods on the finished object (or return a different one).
public class LateEditor implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof Greeter g) {
            System.out.println("  BPP:  greeter already built, greeting = \"" + g.getGreeting() + "\"; can only call setSuffix(\"!\")");
            g.setSuffix("!");
        }
        return bean;
    }
}

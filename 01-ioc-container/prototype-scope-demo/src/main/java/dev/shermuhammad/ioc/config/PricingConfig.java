package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.PriceCalculator;
import dev.shermuhammad.ioc.support.CallCounter;
import dev.shermuhammad.ioc.support.TracingPostProcessor;
import org.springframework.aop.framework.autoproxy.BeanNameAutoProxyCreator;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

/**
 * A prototype, a BeanPostProcessor that prints, and real Spring AOP: BeanNameAutoProxyCreator is
 * the same kind of BPP that @EnableAspectJAutoProxy / @Transactional use, without needing AspectJ.
 */
@Configuration
public class PricingConfig {

    @Bean
    static TracingPostProcessor tracingPostProcessor() {
        return new TracingPostProcessor("priceCalculator");
    }

    @Bean
    static BeanNameAutoProxyCreator autoProxyCreator() {
        var creator = new BeanNameAutoProxyCreator();
        creator.setBeanNames("priceCalculator");
        creator.setInterceptorNames("callCounter");
        creator.setProxyTargetClass(true);
        return creator;
    }

    @Bean
    CallCounter callCounter() {
        return new CallCounter();
    }

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    PriceCalculator priceCalculator() {
        return new PriceCalculator();
    }
}

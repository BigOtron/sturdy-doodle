package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.PaymentClient;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class BrokenConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    PaymentClient paymentClient() {
        return new PaymentClient(System.getenv("PAYMENT_API_KEY_THAT_IS_NEVER_SET"));
    }
}

package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Checkout;
import dev.shermuhammad.ioc.beans.Token;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class CheckoutConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    Token token() {
        return new Token();
    }

    @Bean
    Checkout checkout() {
        return new Checkout();
    }
}

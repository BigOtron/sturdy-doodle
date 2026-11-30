package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Cart;
import dev.shermuhammad.ioc.beans.Order;
import dev.shermuhammad.ioc.beans.ReceiptPrinter;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class ShopConfig {

    @Bean(destroyMethod = "release")
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    Cart cart() {
        return new Cart();
    }

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    Order order(Cart cart) {
        return new Order(cart);
    }

    @Bean
    ReceiptPrinter receiptPrinter() {
        return new ReceiptPrinter();
    }
}

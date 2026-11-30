package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.OrderRepository;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** proxyBeanMethods = false: no subclass, so dataSource() is an ordinary Java call. */
@Configuration(proxyBeanMethods = false)
public class NoProxyConfig {

    @Bean
    SimpleDataSource dataSource() {
        return new SimpleDataSource("jdbc:h2:mem:no-proxy");
    }

    @Bean
    OrderRepository orderRepository() {
        return new OrderRepository(dataSource());
    }
}

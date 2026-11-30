package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.OrderRepository;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

/** @Bean methods on a @Component: "lite" mode, same behaviour as proxyBeanMethods = false. */
@Component
public class LiteComponent {

    @Bean
    SimpleDataSource dataSource() {
        return new SimpleDataSource("jdbc:h2:mem:lite");
    }

    @Bean
    OrderRepository orderRepository() {
        return new OrderRepository(dataSource());
    }
}

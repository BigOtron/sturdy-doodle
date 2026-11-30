package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.OrderRepository;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Full mode: the class is CGLIB-enhanced and dataSource() goes through the container. */
@Configuration
public class FullConfig {

    @Bean
    SimpleDataSource dataSource() {
        return new SimpleDataSource("jdbc:h2:mem:full");
    }

    @Bean
    OrderRepository orderRepository() {
        return new OrderRepository(dataSource());
    }
}

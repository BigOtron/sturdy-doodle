package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.OrderRepository;
import dev.shermuhammad.ioc.beans.OrderService;
import dev.shermuhammad.ioc.beans.ReportGenerator;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Declared top-down on purpose: orderService is pre-instantiated first,
 * so the trace shows its dependencies being created inside its own creation.
 * Dependencies come in as parameters, which is what records them in dependentBeanMap.
 */
@Configuration
public class LifecycleConfig {

    @Bean
    OrderService orderService(OrderRepository orderRepository) {
        return new OrderService(orderRepository);
    }

    @Bean
    OrderRepository orderRepository(SimpleDataSource dataSource) {
        return new OrderRepository(dataSource);
    }

    @Bean
    SimpleDataSource dataSource() {
        return new SimpleDataSource("jdbc:h2:mem:orders");
    }

    @Bean
    @Lazy
    ReportGenerator reportGenerator() {
        return new ReportGenerator();
    }
}

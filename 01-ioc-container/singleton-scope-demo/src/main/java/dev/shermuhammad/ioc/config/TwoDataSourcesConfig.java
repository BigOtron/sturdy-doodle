package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Two @Bean methods returning the same class: two bean definitions, so two singletons. */
@Configuration
public class TwoDataSourcesConfig {

    @Bean
    SimpleDataSource ordersDataSource() {
        return new SimpleDataSource("jdbc:h2:mem:orders");
    }

    @Bean
    SimpleDataSource reportsDataSource() {
        return new SimpleDataSource("jdbc:h2:mem:reports");
    }
}

package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.order.OrderRepo;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotACandidateConfig {
    @Bean public OrderRepo mainRepo() { return new OrderRepo("main"); }

    @Bean(autowireCandidate = false) // never injected by type
    public OrderRepo auditRepo() { return new OrderRepo("audit"); }
}

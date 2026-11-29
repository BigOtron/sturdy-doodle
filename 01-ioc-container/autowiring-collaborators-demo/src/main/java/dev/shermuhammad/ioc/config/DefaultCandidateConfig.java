package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.order.OrderRepo;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DefaultCandidateConfig {
    @Bean public OrderRepo mainRepo() { return new OrderRepo("main"); }

    @Bean(defaultCandidate = false) // 6.2+: injected only where the qualifier is asked for
    @Qualifier("audit")
    public OrderRepo auditRepo() { return new OrderRepo("audit"); }
}

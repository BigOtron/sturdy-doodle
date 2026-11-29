package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.order.CtorService;
import dev.shermuhammad.ioc.beans.order.OrderRepo;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** You call the constructor, but Spring picks the argument: the parameter is autowired. */
@Configuration
public class ParamNameConfig {
    @Bean public OrderRepo jdbcRepo() { return new OrderRepo("jdbc"); }
    @Bean public OrderRepo memRepo()  { return new OrderRepo("mem"); }

    @Bean
    public CtorService svc(OrderRepo jdbcRepo) { return new CtorService(jdbcRepo); }
}

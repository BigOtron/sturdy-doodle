package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.order.CtorService;
import dev.shermuhammad.ioc.beans.order.OrderRepo;
import dev.shermuhammad.ioc.beans.order.SetterService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Two beans of the same type. Explicit wiring picks one without any qualifier. */
@Configuration
public class TwoReposConfig {
    @Bean public OrderRepo jdbcRepo() { return new OrderRepo("jdbc"); }
    @Bean public OrderRepo memRepo()  { return new OrderRepo("mem"); }

    @Bean // explicit + constructor
    public CtorService explicitCtorService() { return new CtorService(memRepo()); }

    @Bean // explicit + setter
    public SetterService explicitSetterService() {
        var s = new SetterService();
        s.setRepo(memRepo());
        return s;
    }
}

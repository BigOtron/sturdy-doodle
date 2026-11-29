package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.concrete.ConcreteLookupCommandManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** You call 'new' here, so the container never gets to choose a subclass. */
@Configuration
public class BeanMethodConfig {

    @Bean
    public ConcreteLookupCommandManager manager() {
        return new ConcreteLookupCommandManager();
    }
}

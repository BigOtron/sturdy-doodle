package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Command;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The same bean as PrototypeCommandConfig, but left at the default singleton scope. */
@Configuration
public class SingletonCommandConfig {

    @Bean
    public Command command() {
        return new Command("singleton");
    }
}

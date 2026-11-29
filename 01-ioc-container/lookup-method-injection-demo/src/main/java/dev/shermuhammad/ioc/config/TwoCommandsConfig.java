package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Command;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class TwoCommandsConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public Command routineCommand() {
        return new Command("routine");
    }

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public Command urgentCommand() {
        return new Command("urgent");
    }
}

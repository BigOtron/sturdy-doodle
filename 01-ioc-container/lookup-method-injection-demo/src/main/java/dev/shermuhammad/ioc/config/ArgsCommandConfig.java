package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Command;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

/** There is no String bean: 'label' can only come from the caller's getBean(.., args). */
@Configuration
public class ArgsCommandConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public Command command(String label) {
        return new Command(label);
    }
}

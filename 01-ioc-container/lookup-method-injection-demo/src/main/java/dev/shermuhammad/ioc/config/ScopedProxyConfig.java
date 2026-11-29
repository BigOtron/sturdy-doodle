package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Command;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;

/** A prototype behind a scoped proxy: every method call on the proxy gets a new target. */
@Configuration
public class ScopedProxyConfig {

    @Bean
    @Scope(value = ConfigurableBeanFactory.SCOPE_PROTOTYPE, proxyMode = ScopedProxyMode.TARGET_CLASS)
    public Command command() {
        return new Command("proxied");
    }
}

package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    // The second way to make a bean: Spring calls this method and keeps what it returns.
    @Bean
    public Clock clock() {
        System.out.println("  ClockConfig.clock()         called");
        return new Clock("UTC");
    }
}

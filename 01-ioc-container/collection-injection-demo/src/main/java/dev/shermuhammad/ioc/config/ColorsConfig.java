package dev.shermuhammad.ioc.config;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ColorsConfig {
    /** A bean that IS a List<String>. */
    @Bean
    public List<String> colors() {
        return List.of("red", "green", "blue");
    }

    /** An unrelated bean that happens to be a String. */
    @Bean
    public String appName() {
        return "collection-demo";
    }
}

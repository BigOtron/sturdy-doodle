package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.JvmSingleton;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Loaded into two contexts to compare a Spring singleton with a GoF one. */
@Configuration
public class PerContainerConfig {

    @Bean
    SimpleDataSource dataSource() {
        return new SimpleDataSource("jdbc:h2:mem:app");
    }

    /** Spring caches whatever the method returns; here that is the JVM-wide instance. */
    @Bean
    JvmSingleton jvmSingleton() {
        return JvmSingleton.INSTANCE;
    }
}

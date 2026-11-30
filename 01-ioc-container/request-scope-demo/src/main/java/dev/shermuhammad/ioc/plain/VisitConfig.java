package dev.shermuhammad.ioc.plain;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.web.context.WebApplicationContext;

/** Only a request-scoped bean, no proxy, nobody depends on it. */
@Configuration(proxyBeanMethods = false)
public class VisitConfig {

    @Bean
    @Scope(WebApplicationContext.SCOPE_REQUEST)
    Visit visit() {
        return new Visit();
    }
}

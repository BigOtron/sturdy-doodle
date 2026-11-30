package dev.shermuhammad.ioc.plain;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** A singleton that injects the plain (unproxied) request-scoped Visit: resolved during refresh(). */
@Configuration(proxyBeanMethods = false)
@Import(VisitConfig.class)
public class EagerVisitLoggerConfig {

    @Bean
    VisitLogger visitLogger(Visit visit) {
        return new VisitLogger(visit);
    }
}

package dev.shermuhammad.ioc.plain;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.web.context.WebApplicationContext;

/** Same singleton, but the Visit is a scoped proxy, so the scope is consulted per call, not in refresh(). */
@Configuration(proxyBeanMethods = false)
public class ProxiedVisitConfig {

    @Bean
    @Scope(value = WebApplicationContext.SCOPE_REQUEST, proxyMode = ScopedProxyMode.TARGET_CLASS)
    Visit visit() {
        return new Visit();
    }

    @Bean
    VisitLogger visitLogger(Visit visit) {
        return new VisitLogger(visit);
    }
}

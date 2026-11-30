package dev.shermuhammad.ioc.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.ContextCleanupListener;

/**
 * Off by default. With demo.cleanup-listener=true, registers the listener a classic web.xml
 * deployment gets from ContextLoaderListener, so application-scoped beans get @PreDestroy.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("demo.cleanup-listener")
public class CleanupListenerConfig {

    @Bean
    ServletListenerRegistrationBean<ContextCleanupListener> contextCleanupListener() {
        return new ServletListenerRegistrationBean<>(new ContextCleanupListener());
    }
}

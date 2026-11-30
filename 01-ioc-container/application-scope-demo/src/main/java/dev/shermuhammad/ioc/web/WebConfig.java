package dev.shermuhammad.ioc.web;

import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class WebConfig {

    /** Registers the non-Spring servlet with the embedded Tomcat at /legacy. */
    @Bean
    ServletRegistrationBean<LegacyServlet> legacyServlet() {
        return new ServletRegistrationBean<>(new LegacyServlet(), "/legacy");
    }
}

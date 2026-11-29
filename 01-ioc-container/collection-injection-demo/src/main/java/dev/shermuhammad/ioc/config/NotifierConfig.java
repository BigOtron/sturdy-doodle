package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.notify.Notifier;
import dev.shermuhammad.ioc.beans.notify.SlackNotifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration
public class NotifierConfig {
    /** SlackNotifier has no @Order on its class; the order comes from this @Bean method. */
    @Bean
    @Order(0)
    public Notifier slackNotifier() {
        return new SlackNotifier();
    }
}

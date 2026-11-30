package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Task;
import dev.shermuhammad.ioc.beans.TaskRunner;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

@Configuration
public class TaskConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    Task task() {
        return new Task();
    }

    @Bean
    TaskRunner taskRunner(Task task) {
        return new TaskRunner(task);
    }
}

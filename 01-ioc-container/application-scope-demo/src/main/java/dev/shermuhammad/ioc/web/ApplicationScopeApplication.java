package dev.shermuhammad.ioc.web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ApplicationScopeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApplicationScopeApplication.class, args);
    }
}

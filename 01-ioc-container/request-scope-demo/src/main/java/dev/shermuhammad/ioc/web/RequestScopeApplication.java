package dev.shermuhammad.ioc.web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The Boot web app. Component scanning starts here, so the plain package is not picked up. */
@SpringBootApplication
public class RequestScopeApplication {

    public static void main(String[] args) {
        SpringApplication.run(RequestScopeApplication.class, args);
    }
}

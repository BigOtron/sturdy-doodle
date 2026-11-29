package dev.shermuhammad.ioc.beans;

import org.springframework.context.annotation.Lazy;

// @Lazy singleton: not created during refresh(), only on the first getBean.
@Lazy
public class Report {
    public Report(OrderRepo repo) {
        System.out.println("  Report(OrderRepo)           created");
    }
}

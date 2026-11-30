package dev.shermuhammad.ioc.web.beans;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.ApplicationScope;

/** One instance per ServletContext, behind a CGLIB scoped proxy. */
@Component
@ApplicationScope
public class AppPreferences {

    private final int id = Ids.next(AppPreferences.class);
    private final String createdBy;
    private volatile String theme = "light";

    /** createdBy is the Spring context whose bean definition created this instance. */
    public AppPreferences(@Value("${demo.context-name:root}") String createdBy) {
        this.createdBy = createdBy;
        Events.record("new " + label() + " by '" + createdBy + "'");
    }

    @PostConstruct
    void init() throws InterruptedException {
        Thread.sleep(50);                      // "load the defaults": a realistic, slow init
        Events.record("@PostConstruct " + label());
    }

    @PreDestroy
    void destroy() {
        Events.record("@PreDestroy " + label() + " theme=" + theme);
    }

    public String label() {
        return "AppPreferences#" + id;
    }

    public String createdBy() {
        return createdBy;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public String describe() {
        return label() + " theme=" + theme;
    }
}

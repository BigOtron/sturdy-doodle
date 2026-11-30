package dev.shermuhammad.ioc.web.beans;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

/** The contrast: a plain singleton with the same lifecycle logging. */
@Component
public class AppStats {

    private final int id = Ids.next(AppStats.class);

    public AppStats() {
        Events.record("new " + label());
    }

    @PreDestroy
    void destroy() {
        Events.record("@PreDestroy " + label());
    }

    public String label() {
        return "AppStats#" + id;
    }
}

package dev.shermuhammad.ioc.plain;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import jakarta.annotation.PreDestroy;

/** A request-scoped bean for the plain-context demos. Defined by @Bean in the configs below. */
public class Visit {

    private final int id = Ids.next(Visit.class);

    public Visit() {
        Events.record("new " + label());
    }

    public String label() {
        return "Visit#" + id;
    }

    @PreDestroy
    void end() {
        Events.record("@PreDestroy " + label());
    }
}

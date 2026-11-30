package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/** Has both lifecycle annotations; used to compare registerSingleton(..) with registerBean(..). */
public class AuditClock {

    private final int id = Ids.next(AuditClock.class);
    private boolean initialized;
    private boolean destroyed;

    @PostConstruct
    void init() {
        initialized = true;
        System.out.println("  @PostConstruct " + this);
    }

    @PreDestroy
    void destroy() {
        destroyed = true;
        System.out.println("  @PreDestroy    " + this);
    }

    public boolean initialized() {
        return initialized;
    }

    public boolean destroyed() {
        return destroyed;
    }

    @Override
    public String toString() {
        return "AuditClock#" + id;
    }
}

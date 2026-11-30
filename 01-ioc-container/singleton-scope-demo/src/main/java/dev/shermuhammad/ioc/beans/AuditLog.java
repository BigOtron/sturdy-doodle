package dev.shermuhammad.ioc.beans;

/** A normal bean that gets the clock injected by type. */
public class AuditLog {

    private final AuditClock clock;

    public AuditLog(AuditClock clock) {
        this.clock = clock;
    }

    public AuditClock clock() {
        return clock;
    }
}

package dev.shermuhammad.ioc.plain;

/** A singleton that depends on a request-scoped Visit. */
public class VisitLogger {

    private final Visit visit;

    public VisitLogger(Visit visit) {
        this.visit = visit;
    }

    public String current() {
        return visit.label();
    }
}

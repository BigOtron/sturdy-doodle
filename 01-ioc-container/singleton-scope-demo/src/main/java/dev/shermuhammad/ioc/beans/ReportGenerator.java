package dev.shermuhammad.ioc.beans;

/** Declared @Lazy in LifecycleConfig: created on first request, not during refresh(). */
public class ReportGenerator {

    private final int id = Ids.next(ReportGenerator.class);

    public ReportGenerator() {
        System.out.println("  new " + this);
    }

    @Override
    public String toString() {
        return "ReportGenerator#" + id;
    }
}

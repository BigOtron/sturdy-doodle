package dev.shermuhammad.ioc.beans;

import java.util.concurrent.atomic.AtomicInteger;

/** A stateful object: set its state, then execute it. Every instance gets a number. */
public class Command {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final AtomicInteger CLOSED = new AtomicInteger();

    private final int id;
    private final String label;
    private Object state;

    public Command(String label) {
        this.id = COUNTER.incrementAndGet();
        this.label = label;
        System.out.println("  new " + this);
    }

    public void setState(Object state) {
        this.state = state;
    }

    public String execute() {
        return this + " ran with state=" + state;
    }

    public int id() {
        return id;
    }

    /** Picked up as the destroy method of a @Bean (destroy method inference). */
    public void close() {
        CLOSED.incrementAndGet();
        System.out.println("  " + this + " closed");
    }

    public static void resetCounter() {
        COUNTER.set(0);
        CLOSED.set(0);
    }

    public static int closedCount() {
        return CLOSED.get();
    }

    @Override
    public String toString() {
        return "Command#" + id + "(" + label + ")";
    }
}

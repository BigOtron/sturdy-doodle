package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PreDestroy;

import java.util.concurrent.atomic.AtomicInteger;

/** A quiet prototype with a destroy callback that only counts, for the tracker pitfall. */
public class Session {

    private static final AtomicInteger DESTROYED = new AtomicInteger();

    private final int id = Ids.next(Session.class);
    private final byte[] buffer = new byte[1024];

    @PreDestroy
    void close() {
        DESTROYED.incrementAndGet();
    }

    public static int destroyed() {
        return DESTROYED.get();
    }

    public static void resetDestroyed() {
        DESTROYED.set(0);
    }

    @Override
    public String toString() {
        return "Session#" + id + "(" + buffer.length + " bytes)";
    }
}

package dev.shermuhammad.ioc.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lifecycle callbacks record here instead of printing, because in a real server they run on a
 * Tomcat thread and would interleave with the client's output. App and the tests read it back.
 */
public final class Events {

    private static final List<String> EVENTS = new CopyOnWriteArrayList<>();

    private Events() {
    }

    public static void record(String event) {
        EVENTS.add(String.format("%-38s on %s", event, Thread.currentThread().getName()));
    }

    /** Returns and clears everything recorded so far. */
    public static List<String> drain() {
        List<String> copy = new ArrayList<>(EVENTS);
        EVENTS.removeAll(copy);
        return copy;
    }

    public static long count(String prefix) {
        return EVENTS.stream().filter(e -> e.startsWith(prefix)).count();
    }

    public static void clear() {
        EVENTS.clear();
    }
}

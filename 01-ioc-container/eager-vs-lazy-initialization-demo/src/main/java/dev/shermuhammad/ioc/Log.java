package dev.shermuhammad.ioc;

import java.util.ArrayList;
import java.util.List;

/** Prints what the container does and remembers it, so tests can check the order. */
public final class Log {
    private static final List<String> EVENTS = new ArrayList<>();

    private Log() {}

    public static void event(String message) {
        EVENTS.add(message);
        System.out.println("  " + message);
    }

    public static List<String> events() { return List.copyOf(EVENTS); }

    public static void clear() { EVENTS.clear(); }
}

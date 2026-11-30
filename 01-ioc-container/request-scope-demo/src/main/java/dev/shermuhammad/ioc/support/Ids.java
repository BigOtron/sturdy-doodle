package dev.shermuhammad.ioc.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Numbers instances per class, so the output shows exactly how many objects exist. */
public final class Ids {

    private static final Map<Class<?>, AtomicInteger> COUNTERS = new ConcurrentHashMap<>();

    private Ids() {
    }

    public static int next(Class<?> type) {
        return COUNTERS.computeIfAbsent(type, t -> new AtomicInteger()).incrementAndGet();
    }

    public static int count(Class<?> type) {
        AtomicInteger counter = COUNTERS.get(type);
        return counter == null ? 0 : counter.get();
    }

    public static void reset() {
        COUNTERS.clear();
    }
}

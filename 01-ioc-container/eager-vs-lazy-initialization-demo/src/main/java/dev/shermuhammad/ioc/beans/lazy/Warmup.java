package dev.shermuhammad.ioc.beans.lazy;

import dev.shermuhammad.ioc.Log;

/** An eager bean that needs the lazy one. */
public class Warmup {
    public Warmup(LazyCache cache) {
        Log.event("Warmup(LazyCache) created");
    }
}

package dev.shermuhammad.ioc.beans.lazy;

import dev.shermuhammad.ioc.Log;
import org.springframework.context.annotation.Lazy;

@Lazy
public class LazyCache {
    public LazyCache() {
        Log.event("LazyCache() created (marked @Lazy)");
    }
}

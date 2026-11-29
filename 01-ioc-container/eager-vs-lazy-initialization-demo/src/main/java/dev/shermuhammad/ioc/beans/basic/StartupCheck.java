package dev.shermuhammad.ioc.beans.basic;

import dev.shermuhammad.ioc.Log;
import org.springframework.context.annotation.Lazy;

/** Explicitly eager: a "lazy by default" post-processor must leave it alone. */
@Lazy(false)
public class StartupCheck {
    public StartupCheck() {
        Log.event("StartupCheck() created (marked @Lazy(false))");
    }
}

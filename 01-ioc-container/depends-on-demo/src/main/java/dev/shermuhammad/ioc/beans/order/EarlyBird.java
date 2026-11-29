package dev.shermuhammad.ioc.beans.order;

import dev.shermuhammad.ioc.Log;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Highest precedence, which sorts injected lists. It does not change when the bean is created. */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EarlyBird {
    public EarlyBird() {
        Log.event("EarlyBird() created");
    }
}

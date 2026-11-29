package dev.shermuhammad.ioc.beans.lazy;

import dev.shermuhammad.ioc.Log;
import org.springframework.context.annotation.Lazy;

/** An eager bean that asks for a lazy proxy at the injection point. */
public class SearchPage {
    private final HeavyIndex index;

    public SearchPage(@Lazy HeavyIndex index) {
        this.index = index;
        Log.event("SearchPage(@Lazy HeavyIndex) created, got " + index.getClass().getSimpleName());
    }

    public HeavyIndex getIndex() { return index; }
}

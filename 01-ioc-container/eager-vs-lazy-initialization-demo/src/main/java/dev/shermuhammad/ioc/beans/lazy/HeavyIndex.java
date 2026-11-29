package dev.shermuhammad.ioc.beans.lazy;

import dev.shermuhammad.ioc.Log;
import org.springframework.context.annotation.Lazy;

@Lazy
public class HeavyIndex {
    public HeavyIndex() {
        Log.event("HeavyIndex() created (marked @Lazy)");
    }

    public int size() { return 42; }
}

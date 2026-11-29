package dev.shermuhammad.ioc.beans.fix;

import org.springframework.context.annotation.Lazy;

/** Breaks a constructor cycle with @Lazy: gets a proxy now, the real LazyB on first call. */
public class LazyA {
    private final LazyB b;

    public LazyA(@Lazy LazyB b) {
        this.b = b;
        System.out.println("  LazyA(@Lazy LazyB) constructed, got " + b.getClass().getSimpleName());
    }

    public LazyB getB() { return b; }
}

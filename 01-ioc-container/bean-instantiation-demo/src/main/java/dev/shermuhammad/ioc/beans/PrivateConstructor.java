package dev.shermuhammad.ioc.beans;

import org.springframework.stereotype.Component;

// Spring makes private constructors accessible, so this still works.
@Component
public class PrivateConstructor {
    private PrivateConstructor() {
        System.out.println("  PrivateConstructor()        created (private)");
    }
}

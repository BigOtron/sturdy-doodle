package dev.shermuhammad.ioc.beans.lookup;

import org.springframework.stereotype.Component;

/** Abstract and @Component, but no @Lookup method: component scanning skips it. */
@Component
public abstract class AbstractWithoutLookup {
}

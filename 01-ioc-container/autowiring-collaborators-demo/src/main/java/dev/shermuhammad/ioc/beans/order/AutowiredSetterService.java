package dev.shermuhammad.ioc.beans.order;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/** Setter injection point, autowired by the annotation post-processor. */
public class AutowiredSetterService {
    private @Nullable OrderRepo repo;

    @Autowired
    public void setRepo(@Qualifier("jdbcRepo") OrderRepo repo) { this.repo = repo; }

    public @Nullable OrderRepo repo() { return repo; }
}

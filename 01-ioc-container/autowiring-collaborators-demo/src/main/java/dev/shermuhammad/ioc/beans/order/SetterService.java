package dev.shermuhammad.ioc.beans.order;

import org.jspecify.annotations.Nullable;

/** Setter injection point, no annotations. */
public class SetterService {
    private @Nullable OrderRepo repo;

    public void setRepo(OrderRepo repo) { this.repo = repo; }

    public @Nullable OrderRepo repo() { return repo; }
}

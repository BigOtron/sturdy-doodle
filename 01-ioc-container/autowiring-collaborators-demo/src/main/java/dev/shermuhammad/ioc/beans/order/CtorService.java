package dev.shermuhammad.ioc.beans.order;

/** Constructor injection point, no annotations. Who picks the repo depends on how it's registered. */
public class CtorService {
    private final OrderRepo repo;

    public CtorService(OrderRepo repo) { this.repo = repo; }

    public OrderRepo repo() { return repo; }
}

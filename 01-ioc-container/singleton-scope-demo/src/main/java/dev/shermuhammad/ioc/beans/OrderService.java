package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PreDestroy;

/** Depends on the repository, which depends on the data source. */
public class OrderService {

    private final int id = Ids.next(OrderService.class);
    private final OrderRepository repository;

    public OrderService(OrderRepository repository) {
        this.repository = repository;
        System.out.println("  new " + this);
    }

    public OrderRepository repository() {
        return repository;
    }

    @PreDestroy
    void close() {
        System.out.println("  @PreDestroy    " + this);
    }

    @Override
    public String toString() {
        return "OrderService#" + id;
    }
}

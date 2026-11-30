package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PreDestroy;

/** Depends on a data source; used for creation and destruction order. */
public class OrderRepository {

    private final int id = Ids.next(OrderRepository.class);
    private final SimpleDataSource dataSource;

    public OrderRepository(SimpleDataSource dataSource) {
        this.dataSource = dataSource;
        System.out.println("  new " + this + " using " + dataSource);
    }

    public SimpleDataSource dataSource() {
        return dataSource;
    }

    @PreDestroy
    void close() {
        System.out.println("  @PreDestroy    " + this);
    }

    @Override
    public String toString() {
        return "OrderRepository#" + id;
    }
}

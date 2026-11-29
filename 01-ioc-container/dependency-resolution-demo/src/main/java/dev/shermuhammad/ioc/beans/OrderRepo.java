package dev.shermuhammad.ioc.beans;

// A plain dependency: other beans hold a *reference* to it.
public class OrderRepo {
    public OrderRepo() {
        System.out.println("  OrderRepo()                 created");
    }
}

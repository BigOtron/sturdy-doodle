package dev.shermuhammad.ioc.beans.order;

public class OrderRepo {
    private final String name;

    public OrderRepo(String name) { this.name = name; }

    @Override public String toString() { return name; }
}

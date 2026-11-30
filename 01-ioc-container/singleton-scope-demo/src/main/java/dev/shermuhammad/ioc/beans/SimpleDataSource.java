package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/** Stands in for a javax.sql.DataSource: one URL, a number, lifecycle callbacks that print. */
public class SimpleDataSource {

    private final int id = Ids.next(SimpleDataSource.class);
    private final String url;

    public SimpleDataSource(String url) {
        this.url = url;
        System.out.println("  new " + this);
    }

    @PostConstruct
    void init() {
        System.out.println("  @PostConstruct " + this);
    }

    @PreDestroy
    void close() {
        System.out.println("  @PreDestroy    " + this);
    }

    public int id() {
        return id;
    }

    @Override
    public String toString() {
        return "SimpleDataSource#" + id + "(" + url + ")";
    }
}

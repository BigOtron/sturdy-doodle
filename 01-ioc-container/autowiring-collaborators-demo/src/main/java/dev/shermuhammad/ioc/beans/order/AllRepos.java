package dev.shermuhammad.ioc.beans.order;

import java.util.List;

/** Collects every OrderRepo that counts as an autowire candidate. */
public class AllRepos {
    private final List<OrderRepo> repos;

    public AllRepos(List<OrderRepo> repos) { this.repos = repos; }

    public List<OrderRepo> repos() { return repos; }
}

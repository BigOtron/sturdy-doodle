package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.annotation.Value;

// One reference (OrderRepo) and three values. Each value starts as a String.
public class OrderService {
    private final OrderRepo repo;
    private final int max;
    private final boolean audit;
    private final String region;

    public OrderService(OrderRepo repo,
                        @Value("${orders.max:100}") int max,
                        @Value("true") boolean audit,
                        @Value("${orders.region}") String region) {
        this.repo = repo;
        this.max = max;
        this.audit = audit;
        this.region = region;
        System.out.println("  OrderService(OrderRepo,...) created");
    }

    public OrderRepo getRepo() { return repo; }
    public int getMax() { return max; }
    public boolean isAudit() { return audit; }
    public String getRegion() { return region; }
}

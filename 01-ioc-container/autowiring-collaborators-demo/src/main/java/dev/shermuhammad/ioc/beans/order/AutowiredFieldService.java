package dev.shermuhammad.ioc.beans.order;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/** Field injection point: only possible with autowiring. */
public class AutowiredFieldService {
    @Autowired
    @Qualifier("jdbcRepo")
    private OrderRepo repo;

    public OrderRepo repo() { return repo; }
}

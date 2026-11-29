package dev.shermuhammad.ioc.beans.order;

import org.springframework.beans.factory.annotation.Qualifier;

/** Constructor injection point, autowired, narrowed by a qualifier. */
public class QualifiedCtorService {
    private final OrderRepo repo;

    public QualifiedCtorService(@Qualifier("jdbcRepo") OrderRepo repo) { this.repo = repo; }

    public OrderRepo repo() { return repo; }
}

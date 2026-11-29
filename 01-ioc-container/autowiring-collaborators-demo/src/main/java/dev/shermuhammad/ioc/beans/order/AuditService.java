package dev.shermuhammad.ioc.beans.order;

import org.springframework.beans.factory.annotation.Qualifier;

/** Asks for the "audit" qualifier explicitly. */
public class AuditService {
    private final OrderRepo repo;

    public AuditService(@Qualifier("audit") OrderRepo repo) { this.repo = repo; }

    public OrderRepo repo() { return repo; }
}

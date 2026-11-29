package dev.shermuhammad.ioc.beans.order;

import org.springframework.beans.factory.annotation.Autowired;

/** The field name matches a bean name: does that bypass autowireCandidate=false? */
public class NamedFieldService {
    @Autowired
    private OrderRepo auditRepo;

    public OrderRepo repo() { return auditRepo; }
}

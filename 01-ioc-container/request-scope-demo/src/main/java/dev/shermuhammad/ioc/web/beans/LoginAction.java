package dev.shermuhammad.ioc.web.beans;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

/** The docs' example bean: one instance per HTTP request, behind a CGLIB scoped proxy. */
@Component
@RequestScope
public class LoginAction {

    private final int id = Ids.next(LoginAction.class);
    private String user;

    public LoginAction() {
        Events.record("new " + label());
    }

    @PostConstruct
    void init() {
        Events.record("@PostConstruct " + label());
    }

    @PreDestroy
    void destroy() {
        Events.record("@PreDestroy " + label() + " user=" + user);
    }

    public String label() {
        return "LoginAction#" + id;
    }

    public String getUser() {
        return user;
    }

    public void setUser(String user) {
        this.user = user;
    }

    /** CGLIB cannot override a final method: called on the proxy, this runs on the empty proxy instance. */
    public final String finalGetUser() {
        return user;
    }
}

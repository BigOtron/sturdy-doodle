package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Service;

/** A singleton that injects the request-scoped LoginAction (really: the scoped proxy). */
@Service
public class GreetingService {

    private final LoginAction loginAction;

    public GreetingService(LoginAction loginAction) {
        this.loginAction = loginAction;
    }

    public String whoIsLoggedIn() {
        return loginAction.label() + " user=" + loginAction.getUser();
    }
}

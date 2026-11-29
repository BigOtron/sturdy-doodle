package dev.shermuhammad.ioc.beans;

import org.springframework.stereotype.Component;

// Two constructors, none marked, no no-arg one: Spring can't choose and fails.
// Not registered by App; see BeanInstantiationTest.
@Component
public class NoChoice {
    public NoChoice(Repo repo) {
    }

    public NoChoice(Repo repo, OneConstructor other) {
    }
}

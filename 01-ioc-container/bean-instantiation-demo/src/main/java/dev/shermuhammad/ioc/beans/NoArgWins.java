package dev.shermuhammad.ioc.beans;

import org.springframework.stereotype.Component;

// Two constructors, none marked: Spring quietly picks the no-arg one.
@Component
public class NoArgWins {
    private Repo repo;

    public NoArgWins() {
        System.out.println("  NoArgWins()                 created");
    }

    public NoArgWins(Repo repo) {
        this.repo = repo;
        System.out.println("  NoArgWins(Repo)             created");
    }

    public Repo getRepo() {
        return repo;
    }
}

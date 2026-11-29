package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

// Two constructors, one marked with @Autowired: the marked one wins.
@Component
public class MarkedWins {
    private Repo repo;

    public MarkedWins() {
        System.out.println("  MarkedWins()                created");
    }

    @Autowired
    public MarkedWins(Repo repo) {
        this.repo = repo;
        System.out.println("  MarkedWins(Repo)            created");
    }

    public Repo getRepo() {
        return repo;
    }
}

package dev.shermuhammad.ioc.beans;

import org.springframework.stereotype.Component;

// Only one constructor: Spring uses it. No @Autowired needed.
@Component
public class OneConstructor {
    private final Repo repo;

    public OneConstructor(Repo repo) {
        this.repo = repo;
        System.out.println("  OneConstructor(Repo)        created");
    }

    public Repo getRepo() {
        return repo;
    }
}

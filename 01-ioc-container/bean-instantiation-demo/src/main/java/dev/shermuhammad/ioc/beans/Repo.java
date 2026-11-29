package dev.shermuhammad.ioc.beans;

import org.springframework.stereotype.Component;

@Component
public class Repo {
    public Repo() {
        System.out.println("  Repo()                      created");
    }
}

package dev.shermuhammad.ioc.beans.garage;

public class Engine {
    private final String name;

    public Engine(String name) { this.name = name; }

    @Override public String toString() { return name; }
}

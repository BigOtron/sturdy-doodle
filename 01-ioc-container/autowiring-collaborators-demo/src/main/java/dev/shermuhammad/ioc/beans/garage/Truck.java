package dev.shermuhammad.ioc.beans.garage;

/** One constructor, no annotations: used with AUTOWIRE_CONSTRUCTOR. */
public class Truck {
    private final Engine engine;

    public Truck(Engine engine) {
        System.out.println("  Truck(" + engine + ")");
        this.engine = engine;
    }

    public Engine getEngine() { return engine; }
}

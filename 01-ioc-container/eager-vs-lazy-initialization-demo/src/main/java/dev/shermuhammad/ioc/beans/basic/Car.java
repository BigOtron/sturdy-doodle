package dev.shermuhammad.ioc.beans.basic;

import dev.shermuhammad.ioc.Log;

public class Car {
    private final Engine engine;

    public Car(Engine engine) {
        this.engine = engine;
        Log.event("Car(Engine) created");
    }

    public Engine getEngine() { return engine; }
}

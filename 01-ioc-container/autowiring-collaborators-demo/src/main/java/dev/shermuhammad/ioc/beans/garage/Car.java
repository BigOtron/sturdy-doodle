package dev.shermuhammad.ioc.beans.garage;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** A plain JavaBean: no annotations. Only a definition-level autowire mode can fill it. */
public class Car {
    private @Nullable Engine engine;
    private @Nullable Radio radio;
    private @Nullable String model;
    private @Nullable List<Speaker> speakers;

    public void setEngine(Engine engine) {
        System.out.println("  Car.setEngine(" + engine + ")");
        this.engine = engine;
    }

    public void setRadio(Radio radio) {
        System.out.println("  Car.setRadio(" + radio + ")");
        this.radio = radio;
    }

    public void setModel(String model) {
        System.out.println("  Car.setModel(" + model + ")");
        this.model = model;
    }

    public void setSpeakers(List<Speaker> speakers) {
        System.out.println("  Car.setSpeakers(" + speakers + ")");
        this.speakers = speakers;
    }

    public @Nullable Engine getEngine() { return engine; }
    public @Nullable Radio getRadio() { return radio; }
    public @Nullable String getModel() { return model; }
    public @Nullable List<Speaker> getSpeakers() { return speakers; }

    @Override public String toString() {
        return "Car[engine=" + engine + ", radio=" + radio + ", model=" + model + ", speakers=" + speakers + "]";
    }
}

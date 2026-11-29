package dev.shermuhammad.ioc.beans.ready;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;

/** The collaborator (the docs' bean B). It goes through every lifecycle step. */
public class Warehouse implements InitializingBean {
    private String name;
    private boolean open;

    public Warehouse() {
        Log.event("Warehouse() constructed");
    }

    @Value("${warehouse.name:central}")
    public void setName(String name) {
        this.name = name;
        Log.event("Warehouse.setName(" + name + ")");
    }

    @Override
    public void afterPropertiesSet() {
        Log.event("Warehouse.afterPropertiesSet()");
    }

    /** Registered as the bean's init method. */
    public void open() {
        open = true;
        Log.event("Warehouse.open()               (init method)");
    }

    public boolean isOpen() { return open; }
    public String getName() { return name; }
}

package dev.shermuhammad.ioc.beans.ready;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.annotation.Autowired;

/** The dependent bean (the docs' bean A). It checks what state its collaborator arrives in. */
public class Shop {
    private Warehouse warehouse;
    private boolean warehouseWasOpenWhenInjected;

    public Shop() {
        Log.event("Shop() constructed");
    }

    @Autowired
    public void setWarehouse(Warehouse warehouse) {
        this.warehouse = warehouse;
        warehouseWasOpenWhenInjected = warehouse.isOpen();
        Log.event("Shop.setWarehouse(..) injected, warehouse.isOpen() = " + warehouse.isOpen());
    }

    public Warehouse getWarehouse() { return warehouse; }
    public boolean warehouseWasOpenWhenInjected() { return warehouseWasOpenWhenInjected; }
}

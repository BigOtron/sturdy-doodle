package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PreDestroy;

/** A plain singleton with a destroy callback, for contrast with the prototypes. */
public class ReceiptPrinter {

    private boolean destroyed;

    @PreDestroy
    void shutdown() {
        destroyed = true;
        System.out.println("  @PreDestroy             ReceiptPrinter (singleton)");
    }

    public boolean destroyed() {
        return destroyed;
    }
}

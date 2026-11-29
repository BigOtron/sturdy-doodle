package dev.shermuhammad.ioc.beans.broken;

import dev.shermuhammad.ioc.Log;

/** Refers to a bean that doesn't exist. */
public class InvoiceService {
    public InvoiceService(TaxCalculator calculator) {
        Log.event("InvoiceService(TaxCalculator) created");
    }
}

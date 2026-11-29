package dev.shermuhammad.ioc.beans.broken;

/** Nothing implements this, so no bean of this type exists. */
public interface TaxCalculator {
    long tax(long amount);
}

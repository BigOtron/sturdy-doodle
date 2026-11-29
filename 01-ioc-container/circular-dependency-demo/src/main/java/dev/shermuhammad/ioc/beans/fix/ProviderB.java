package dev.shermuhammad.ioc.beans.fix;

public class ProviderB {
    private final ProviderA a;

    public ProviderB(ProviderA a) {
        this.a = a;
        System.out.println("  ProviderB(ProviderA) constructed");
    }

    public ProviderA getA() { return a; }
}

package dev.shermuhammad.ioc.beans.fix;

import org.springframework.beans.factory.ObjectProvider;

/** Breaks a constructor cycle with ObjectProvider: asks for ProviderB only when it needs it. */
public class ProviderA {
    private final ObjectProvider<ProviderB> b;

    public ProviderA(ObjectProvider<ProviderB> b) {
        this.b = b;
        System.out.println("  ProviderA(ObjectProvider<ProviderB>) constructed");
    }

    public ProviderB getB() { return b.getObject(); }
}

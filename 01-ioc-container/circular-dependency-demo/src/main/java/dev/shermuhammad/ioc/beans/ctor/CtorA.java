package dev.shermuhammad.ioc.beans.ctor;

/** Needs CtorB in its constructor. CtorB needs CtorA in its constructor. */
public class CtorA {
    private final CtorB b;

    public CtorA(CtorB b) {
        this.b = b;
        System.out.println("  CtorA(CtorB) constructed");
    }

    public CtorB getB() { return b; }
}

package dev.shermuhammad.ioc.beans.ctor;

public class CtorB {
    private final CtorA a;

    public CtorB(CtorA a) {
        this.a = a;
        System.out.println("  CtorB(CtorA) constructed");
    }

    public CtorA getA() { return a; }
}

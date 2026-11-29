package dev.shermuhammad.ioc.beans.fix;

public class LazyB {
    private final LazyA a;

    public LazyB(LazyA a) {
        this.a = a;
        System.out.println("  LazyB(LazyA) constructed");
    }

    public LazyA getA() { return a; }

    public String hello() { return "hello from LazyB"; }
}

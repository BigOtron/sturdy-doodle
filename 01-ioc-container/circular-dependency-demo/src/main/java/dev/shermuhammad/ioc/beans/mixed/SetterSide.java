package dev.shermuhammad.ioc.beans.mixed;

import org.springframework.beans.factory.annotation.Autowired;

/** Setter side of a mixed cycle: can be constructed first and get CtorSide later. */
public class SetterSide {
    private CtorSide ctorSide;

    public SetterSide() {
        System.out.println("  SetterSide() constructed");
    }

    @Autowired
    public void setCtorSide(CtorSide ctorSide) {
        this.ctorSide = ctorSide;
        System.out.println("  SetterSide.setCtorSide(CtorSide) injected");
    }

    public CtorSide getCtorSide() { return ctorSide; }
}

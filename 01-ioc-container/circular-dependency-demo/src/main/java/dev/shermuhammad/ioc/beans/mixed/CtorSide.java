package dev.shermuhammad.ioc.beans.mixed;

/** Constructor side of a mixed cycle: needs SetterSide before it exists. */
public class CtorSide {
    private final SetterSide setterSide;

    public CtorSide(SetterSide setterSide) {
        this.setterSide = setterSide;
        System.out.println("  CtorSide(SetterSide) constructed");
    }

    public SetterSide getSetterSide() { return setterSide; }
}

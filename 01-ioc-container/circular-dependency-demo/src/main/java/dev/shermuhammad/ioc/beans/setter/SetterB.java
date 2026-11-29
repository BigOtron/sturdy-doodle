package dev.shermuhammad.ioc.beans.setter;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

public class SetterB implements InitializingBean {
    private SetterA a;
    private boolean aWasFinishedWhenInjected;
    private boolean aWasFinishedInInit;

    public SetterB() {
        System.out.println("  SetterB()                    constructed");
    }

    @Autowired
    public void setA(SetterA a) {
        this.a = a;
        aWasFinishedWhenInjected = a.getB() != null;
        System.out.println("  SetterB.setA(SetterA)        injected, a.getB() = " + a.getB());
    }

    @Override
    public void afterPropertiesSet() {
        aWasFinishedInInit = a.getB() != null;
        System.out.println("  SetterB.afterPropertiesSet() SetterB is finished, a.getB() = " + a.getB());
    }

    public SetterA getA() { return a; }
    public boolean aWasFinishedWhenInjected() { return aWasFinishedWhenInjected; }
    public boolean aWasFinishedInInit() { return aWasFinishedInInit; }
}

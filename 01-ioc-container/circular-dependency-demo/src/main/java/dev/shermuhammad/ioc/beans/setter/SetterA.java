package dev.shermuhammad.ioc.beans.setter;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

/** Gets SetterB through a setter, so it can be constructed before SetterB exists. */
public class SetterA implements InitializingBean {
    private SetterB b;

    public SetterA() {
        System.out.println("  SetterA()                    constructed");
    }

    @Autowired
    public void setB(SetterB b) {
        this.b = b;
        System.out.println("  SetterA.setB(SetterB)        injected");
    }

    @Override
    public void afterPropertiesSet() {
        System.out.println("  SetterA.afterPropertiesSet() SetterA is finished");
    }

    public SetterB getB() { return b; }
}

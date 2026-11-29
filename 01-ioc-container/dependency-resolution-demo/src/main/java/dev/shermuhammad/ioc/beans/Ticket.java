package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;

// Prototype: never created during refresh(); a new one on every getBean.
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class Ticket {
    private static int counter;
    private final int number = ++counter;

    public Ticket() {
        System.out.println("  Ticket()                    created #" + number);
    }

    public int getNumber() { return number; }
}

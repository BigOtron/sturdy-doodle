package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.InitializingBean;

/** A prototype that gets wrapped in an AOP proxy. Not final, so CGLIB can subclass it. */
public class PriceCalculator implements InitializingBean {

    private final int id = Ids.next(PriceCalculator.class);

    public PriceCalculator() {
        System.out.println("  new " + this);
    }

    @PostConstruct
    void postConstruct() {
        System.out.println("  @PostConstruct          " + this);
    }

    @Override
    public void afterPropertiesSet() {
        System.out.println("  afterPropertiesSet      " + this);
    }

    public int price(int cents) {
        return cents * 2;
    }

    public int id() {
        return id;
    }

    @Override
    public String toString() {
        return "PriceCalculator#" + id;
    }
}

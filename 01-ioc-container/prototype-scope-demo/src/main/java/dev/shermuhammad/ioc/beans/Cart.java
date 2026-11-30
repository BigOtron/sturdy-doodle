package dev.shermuhammad.ioc.beans;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

import java.util.ArrayList;
import java.util.List;

/**
 * A prototype with every init and destroy callback Spring knows: annotations, interfaces and a
 * custom destroy method ({@code release}, declared in {@code @Bean(destroyMethod = "release")}).
 * Each callback prints and is recorded, so tests can check which ones ran.
 */
public class Cart implements InitializingBean, DisposableBean {

    private final int id = Ids.next(Cart.class);
    private final List<String> callbacks = new ArrayList<>();

    public Cart() {
        System.out.println("  new " + this);
    }

    @PostConstruct
    void postConstruct() {
        record("@PostConstruct");
    }

    @Override
    public void afterPropertiesSet() {
        record("afterPropertiesSet");
    }

    @PreDestroy
    void preDestroy() {
        record("@PreDestroy");
    }

    @Override
    public void destroy() {
        record("DisposableBean.destroy");
    }

    public void release() {
        record("release (destroyMethod)");
    }

    private void record(String callback) {
        callbacks.add(callback);
        System.out.printf("  %-23s %s%n", callback, this);
    }

    public List<String> callbacks() {
        return List.copyOf(callbacks);
    }

    @Override
    public String toString() {
        return "Cart#" + id;
    }
}

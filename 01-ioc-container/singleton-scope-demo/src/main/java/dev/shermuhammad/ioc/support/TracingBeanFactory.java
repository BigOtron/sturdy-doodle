package dev.shermuhammad.ioc.support;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * Prints the three protected hooks of DefaultSingletonBeanRegistry that getSingleton(name, factory)
 * calls around every singleton creation. Spring's own infrastructure beans are filtered out.
 */
public class TracingBeanFactory extends DefaultListableBeanFactory {

    private int depth;

    @Override
    protected void beforeSingletonCreation(String beanName) {
        super.beforeSingletonCreation(beanName);
        if (traced(beanName)) {
            print("beforeSingletonCreation(" + beanName + ")  inCreation=" + isCurrentlyInCreation(beanName));
            depth++;
        }
    }

    @Override
    protected void afterSingletonCreation(String beanName) {
        super.afterSingletonCreation(beanName);
        if (traced(beanName)) {
            depth--;
            print("afterSingletonCreation(" + beanName + ")");
        }
    }

    @Override
    protected void addSingleton(String beanName, Object singletonObject) {
        super.addSingleton(beanName, singletonObject);
        if (traced(beanName)) {
            print("addSingleton(" + beanName + ")  -> singletonObjects");
        }
    }

    private static boolean traced(String beanName) {
        return !beanName.startsWith("org.springframework");
    }

    private void print(String line) {
        System.out.println("  " + "  ".repeat(depth) + line);
    }
}

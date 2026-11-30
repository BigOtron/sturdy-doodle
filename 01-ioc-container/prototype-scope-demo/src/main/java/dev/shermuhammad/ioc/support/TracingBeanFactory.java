package dev.shermuhammad.ioc.support;

import org.springframework.beans.factory.support.AbstractBeanFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.TreeSet;

/**
 * Prints the protected hooks that doGetBean's prototype branch calls, the raw value of the
 * ThreadLocal they maintain, and the destruction-registration step that skips prototypes.
 * Spring's own infrastructure beans are filtered out.
 */
public class TracingBeanFactory extends DefaultListableBeanFactory {

    private static final Field IN_CREATION;

    static {
        try {
            IN_CREATION = AbstractBeanFactory.class.getDeclaredField("prototypesCurrentlyInCreation");
            IN_CREATION.setAccessible(true);
        } catch (NoSuchFieldException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int depth;

    @Override
    protected void beforePrototypeCreation(String beanName) {
        super.beforePrototypeCreation(beanName);
        if (traced(beanName)) {
            print("beforePrototypeCreation(" + beanName + ")  threadLocal=" + inCreation());
            depth++;
        }
    }

    @Override
    protected void afterPrototypeCreation(String beanName) {
        super.afterPrototypeCreation(beanName);
        if (traced(beanName)) {
            depth--;
            print("afterPrototypeCreation(" + beanName + ")   threadLocal=" + inCreation());
        }
    }

    @Override
    protected void registerDisposableBeanIfNecessary(String beanName, Object bean, RootBeanDefinition mbd) {
        if (traced(beanName)) {
            print("registerDisposableBeanIfNecessary(" + beanName + ")  prototype=" + mbd.isPrototype()
                    + " hasDestroyCallbacks=" + requiresDestruction(bean, mbd));
        }
        super.registerDisposableBeanIfNecessary(beanName, bean, mbd);
    }

    @Override
    public void registerDisposableBean(String beanName, org.springframework.beans.factory.DisposableBean bean) {
        super.registerDisposableBean(beanName, bean);
        if (traced(beanName)) {
            print("  -> registerDisposableBean(" + beanName + ")  added to disposableBeans");
        }
    }

    /** The raw ThreadLocal value: null, a String for one prototype, a Set for nested ones. */
    private Object inCreation() {
        try {
            Object value = ((ThreadLocal<?>) IN_CREATION.get(this)).get();
            return value instanceof Collection<?> set ? "Set" + new TreeSet<>(set) : value == null ? null : "\"" + value + "\"";
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean traced(String beanName) {
        return !beanName.startsWith("org.springframework");
    }

    private void print(String line) {
        System.out.println("  " + "  ".repeat(depth) + line);
    }
}

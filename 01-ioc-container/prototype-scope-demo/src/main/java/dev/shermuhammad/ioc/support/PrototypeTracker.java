package dev.shermuhammad.ioc.support;

import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The reference docs' suggestion: "a custom bean post-processor which holds a reference to beans
 * that need to be cleaned up". It remembers every prototype it sees and destroys them when the
 * context closes (this BPP is itself a singleton, so its destroy() runs on close).
 * strong = plain references (every prototype lives until close), weak = WeakReferences.
 */
public class PrototypeTracker implements BeanPostProcessor, BeanFactoryAware, DisposableBean {

    private record Tracked(String beanName, Supplier<Object> ref) {
    }

    private final boolean weak;
    private final List<Tracked> tracked = new ArrayList<>();
    private ConfigurableListableBeanFactory beanFactory;

    public PrototypeTracker(boolean weak) {
        this.weak = weak;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) {
        this.beanFactory = (ConfigurableListableBeanFactory) beanFactory;
    }

    @Override
    public synchronized Object postProcessAfterInitialization(Object bean, String beanName) {
        if (beanFactory.containsBeanDefinition(beanName) && beanFactory.isPrototype(beanName)) {
            if (weak) {
                Reference<Object> ref = new WeakReference<>(bean);
                tracked.add(new Tracked(beanName, ref::get));
            } else {
                tracked.add(new Tracked(beanName, () -> bean));
            }
        }
        return bean;
    }

    /** How many tracked prototypes are still reachable. */
    public synchronized long alive() {
        return tracked.stream().map(t -> t.ref().get()).filter(Objects::nonNull).count();
    }

    @Override
    public synchronized void destroy() {
        for (Tracked t : tracked) {
            Object bean = t.ref().get();
            if (bean != null) {
                beanFactory.destroyBean(t.beanName(), bean);
            }
        }
        tracked.clear();
    }
}

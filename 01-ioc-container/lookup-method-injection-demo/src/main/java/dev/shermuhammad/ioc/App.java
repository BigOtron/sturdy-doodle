package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import dev.shermuhammad.ioc.beans.args.ArgsCommandManager;
import dev.shermuhammad.ioc.beans.aware.AwareCommandManager;
import dev.shermuhammad.ioc.beans.concrete.ConcreteLookupCommandManager;
import dev.shermuhammad.ioc.beans.lookup.LookupCommandManager;
import dev.shermuhammad.ioc.beans.named.NamedLookupCommandManager;
import dev.shermuhammad.ioc.beans.named.TypeLookupCommandManager;
import dev.shermuhammad.ioc.beans.provider.JakartaProviderCommandManager;
import dev.shermuhammad.ioc.beans.provider.ProviderCommandManager;
import dev.shermuhammad.ioc.beans.stale.FieldCommandManager;
import dev.shermuhammad.ioc.config.ArgsCommandConfig;
import dev.shermuhammad.ioc.config.BeanMethodConfig;
import dev.shermuhammad.ioc.config.PrototypeCommandConfig;
import dev.shermuhammad.ioc.config.ProviderConfig;
import dev.shermuhammad.ioc.config.ScopedProxyConfig;
import dev.shermuhammad.ioc.config.SingletonCommandConfig;
import dev.shermuhammad.ioc.config.TwoCommandsConfig;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.lang.reflect.Modifier;

public class App {

    static final String BEANS = "dev.shermuhammad.ioc.beans.";

    public static void main(String[] args) {
        stalePrototype();
        applicationContextAware();
        lookupByType();
        singletonTarget();
        lookupByName();
        lookupOnBeanMethod();
        lookupWithArguments();
        providers();
        scopedProxy();
    }

    /** register() the config classes, scan() the packages, then refresh(). */
    static AnnotationConfigApplicationContext context(Class<?>[] configs, String... packages) {
        var ctx = new AnnotationConfigApplicationContext();
        if (configs.length > 0) {
            ctx.register(configs);
        }
        if (packages.length > 0) {
            ctx.scan(packages);
        }
        ctx.refresh();
        return ctx;
    }

    static Class<?>[] configs(Class<?>... configs) {
        return configs;
    }

    static void callThreeTimes(CommandManager manager) {
        for (String state : new String[] {"A", "B", "C"}) {
            System.out.println("process(" + state + ") -> " + manager.process(state));
        }
    }

    static void stalePrototype() {
        System.out.println("== 1. The problem: a prototype injected into a singleton ==");
        Command.resetCounter();
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "stale")) {
            callThreeTimes(ctx.getBean(FieldCommandManager.class));
            System.out.println("close():");
        }
        System.out.println("(no 'closed' line: the container never destroys prototypes)");
        System.out.println();
    }

    static void applicationContextAware() {
        System.out.println("== 2. ApplicationContextAware: ask the container on every call ==");
        Command.resetCounter();
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "aware")) {
            callThreeTimes(ctx.getBean(AwareCommandManager.class));
        }
        System.out.println();
    }

    static void lookupByType() {
        System.out.println("== 3. @Lookup by return type ==");
        Command.resetCounter();
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "lookup")) {
            LookupCommandManager manager = ctx.getBean(LookupCommandManager.class);
            Class<?> actual = manager.getClass();
            System.out.println("declared class abstract?      " + Modifier.isAbstract(LookupCommandManager.class.getModifiers()));
            System.out.println("actual class                  = " + actual.getSimpleName());
            System.out.println("its superclass                = " + actual.getSuperclass().getSimpleName());
            System.out.println("ctx.getType(..)               = " + ctx.getType("lookupCommandManager").getSimpleName());
            var registered = (AbstractBeanDefinition) ctx.getBeanFactory().getBeanDefinition("lookupCommandManager");
            var merged = ctx.getBeanFactory().getMergedBeanDefinition("lookupCommandManager");
            System.out.println("overrides on registered def   = " + registered.getMethodOverrides().getOverrides());
            System.out.println("overrides on merged def       = " + ((AbstractBeanDefinition) merged).getMethodOverrides().getOverrides());
            System.out.println("abstract @Component without @Lookup scanned? " + ctx.containsBean("abstractWithoutLookup"));
            callThreeTimes(manager);
        }
        System.out.println();
    }

    static void singletonTarget() {
        System.out.println("== 4. @Lookup with a singleton target ==");
        Command.resetCounter();
        try (var ctx = context(configs(SingletonCommandConfig.class), BEANS + "lookup")) {
            callThreeTimes(ctx.getBean(LookupCommandManager.class));
            System.out.println("close():");
        }
        System.out.println();
    }

    static void lookupByName() {
        System.out.println("== 5. Two Command beans: @Lookup(\"urgentCommand\") vs plain @Lookup ==");
        Command.resetCounter();
        try (var ctx = context(configs(TwoCommandsConfig.class), BEANS + "named")) {
            System.out.println("context started; both managers exist");
            System.out.println("by name -> " + ctx.getBean(NamedLookupCommandManager.class).process("A"));
            try {
                ctx.getBean(TypeLookupCommandManager.class).process("B");
            } catch (RuntimeException ex) {
                System.out.println("by type -> FAILED at call time: " + ex.getClass().getSimpleName());
                System.out.println("  message: " + ex.getMessage());
            }
        }
        System.out.println();
    }

    static void lookupOnBeanMethod() {
        System.out.println("== 6. The same class: scanned vs returned from a @Bean method ==");
        Command.resetCounter();
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "concrete")) {
            var manager = ctx.getBean(ConcreteLookupCommandManager.class);
            System.out.println("scanned:  class = " + manager.getClass().getSimpleName());
            System.out.println("scanned:  process(A) -> " + manager.process("A"));
        }
        try (var ctx = context(configs(PrototypeCommandConfig.class, BeanMethodConfig.class))) {
            var manager = ctx.getBean(ConcreteLookupCommandManager.class);
            System.out.println("@Bean:    class = " + manager.getClass().getSimpleName());
            try {
                manager.process("A");
            } catch (UnsupportedOperationException ex) {
                System.out.println("@Bean:    process(A) -> " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
        System.out.println();
    }

    static void lookupWithArguments() {
        System.out.println("== 7. Beyond the docs: a lookup method with arguments ==");
        Command.resetCounter();
        try (var ctx = context(configs(ArgsCommandConfig.class), BEANS + "args")) {
            var manager = ctx.getBean(ArgsCommandManager.class);
            System.out.println("process(\"first\", A)  -> " + manager.process("first", "A"));
            System.out.println("process(\"second\", B) -> " + manager.process("second", "B"));
        }
        System.out.println();
    }

    static void providers() {
        System.out.println("== 8. ObjectProvider and jakarta.inject.Provider, from @Bean methods ==");
        Command.resetCounter();
        try (var ctx = context(configs(PrototypeCommandConfig.class, ProviderConfig.class))) {
            var spring = ctx.getBean(ProviderCommandManager.class);
            System.out.println("ObjectProvider: class = " + spring.getClass().getSimpleName());
            System.out.println("ObjectProvider: process(A) -> " + spring.process("A"));
            System.out.println("ObjectProvider: process(B) -> " + spring.process("B"));
            var jakarta = ctx.getBean(JakartaProviderCommandManager.class);
            System.out.println("Provider:       process(C) -> " + jakarta.process("C"));
            System.out.println("Provider:       process(D) -> " + jakarta.process("D"));
        }
        System.out.println();
    }

    static void scopedProxy() {
        System.out.println("== 9. Pitfall: a prototype scoped proxy ==");
        Command.resetCounter();
        try (var ctx = context(configs(ScopedProxyConfig.class), BEANS + "stale")) {
            System.out.println("bean names = " + String.join(", ", ctx.getBeanNamesForType(Command.class)));
            var manager = ctx.getBean(FieldCommandManager.class);
            System.out.println("process(A) -> " + manager.process("A"));
            System.out.println("process(B) -> " + manager.process("B"));
        }
    }
}

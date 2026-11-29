package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.Command;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.util.ClassUtils;

import static dev.shermuhammad.ioc.App.BEANS;
import static dev.shermuhammad.ioc.App.configs;
import static dev.shermuhammad.ioc.App.context;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookupMethodInjectionTest {

    /** A final class can't be subclassed, so the context fails to start. */
    static final class FinalClassManager {
        @Lookup
        public Command createCommand() {
            return null;
        }
    }

    /** A final method can't be overridden, so CGLIB quietly leaves it alone. */
    static class FinalMethodManager {
        @Lookup
        public final Command createCommand() {
            return null;
        }
    }

    @BeforeEach
    void resetCounter() {
        Command.resetCounter();
    }

    private static Object mergedOverrides(AnnotationConfigApplicationContext ctx, String name) {
        return ((AbstractBeanDefinition) ctx.getBeanFactory().getMergedBeanDefinition(name))
                .getMethodOverrides().getOverrides().size();
    }

    @Test
    void aPrototypeInjectedIntoASingletonIsCreatedOnce() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "stale")) {
            var manager = ctx.getBean(FieldCommandManager.class);
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#1"));
            assertEquals(2, ctx.getBean(Command.class).id(), "getBean still creates a new one");
        }
    }

    @Test
    void applicationContextAwareGetsANewPrototypeOnEveryCall() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "aware")) {
            var manager = ctx.getBean(AwareCommandManager.class);
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#2"));
        }
    }

    @Test
    void lookupBeanIsACglibSubclassOfTheAbstractClass() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "lookup")) {
            Class<?> actual = ctx.getBean(LookupCommandManager.class).getClass();
            assertTrue(actual.getName().contains("$$SpringCGLIB$$"));
            assertSame(LookupCommandManager.class, actual.getSuperclass());
            assertSame(LookupCommandManager.class, ClassUtils.getUserClass(actual));
            assertSame(actual, ctx.getType("lookupCommandManager"), "the predicted type is the subclass");
        }
    }

    @Test
    void theLookupOverrideIsAddedToTheMergedDefinitionOnly() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "lookup")) {
            var registered = (AbstractBeanDefinition) ctx.getBeanFactory().getBeanDefinition("lookupCommandManager");
            assertTrue(registered.getMethodOverrides().isEmpty());
            assertEquals(1, mergedOverrides(ctx, "lookupCommandManager"));
        }
    }

    @Test
    void scanningSkipsAbstractClassesWithoutLookupMethods() {
        try (var ctx = context(configs(), BEANS + "lookup")) {
            assertTrue(ctx.containsBean("lookupCommandManager"));
            assertFalse(ctx.containsBean("abstractWithoutLookup"));
        }
    }

    @Test
    void registeringTheAbstractClassDirectlyWorksToo() {
        try (var ctx = new AnnotationConfigApplicationContext(PrototypeCommandConfig.class, LookupCommandManager.class)) {
            assertTrue(ctx.getBean(LookupCommandManager.class).process("A").startsWith("Command#1"));
        }
    }

    @Test
    void lookupReturnsANewPrototypeOnEveryCall() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "lookup")) {
            var manager = ctx.getBean(LookupCommandManager.class);
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#2"));
            assertTrue(manager.process("C").startsWith("Command#3"));
        }
    }

    @Test
    void theScopeOfTheTargetDecidesSoASingletonTargetIsAlwaysTheSame() {
        try (var ctx = context(configs(SingletonCommandConfig.class), BEANS + "lookup")) {
            var manager = ctx.getBean(LookupCommandManager.class);
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#1"));
        }
        assertEquals(1, Command.closedCount(), "the singleton is destroyed on close()");
    }

    @Test
    void prototypesAreNeverDestroyedByTheContainer() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "lookup")) {
            var manager = ctx.getBean(LookupCommandManager.class);
            manager.process("A");
            manager.process("B");
        }
        assertEquals(0, Command.closedCount());
    }

    @Test
    void lookupByNamePicksThatBean() {
        try (var ctx = context(configs(TwoCommandsConfig.class), BEANS + "named")) {
            assertEquals("Command#1(urgent) ran with state=A", ctx.getBean(NamedLookupCommandManager.class).process("A"));
        }
    }

    @Test
    void ambiguousLookupByTypeFailsOnlyWhenTheMethodIsCalled() {
        try (var ctx = context(configs(TwoCommandsConfig.class), BEANS + "named")) {
            var manager = ctx.getBean(TypeLookupCommandManager.class); // startup was fine
            var ex = assertThrowsExactly(NoUniqueBeanDefinitionException.class, () -> manager.process("A"));
            assertEquals(2, ex.getNumberOfBeansFound());
        }
    }

    @Test
    void lookupIsIgnoredOnAnInstanceReturnedFromABeanMethod() {
        try (var ctx = context(configs(PrototypeCommandConfig.class, BeanMethodConfig.class))) {
            var manager = ctx.getBean(ConcreteLookupCommandManager.class);
            assertSame(ConcreteLookupCommandManager.class, manager.getClass());
            assertEquals(0, mergedOverrides(ctx, "manager"), "no override was even registered");
            assertThrowsExactly(UnsupportedOperationException.class, () -> manager.process("A"));
        }
    }

    @Test
    void theSameClassWhenScannedGetsItsConcreteLookupMethodOverridden() {
        try (var ctx = context(configs(PrototypeCommandConfig.class), BEANS + "concrete")) {
            var manager = ctx.getBean(ConcreteLookupCommandManager.class);
            assertTrue(manager.getClass().getName().contains("$$SpringCGLIB$$"));
            assertEquals("Command#1(prototype) ran with state=A", manager.process("A"));
        }
    }

    @Test
    void lookupMethodArgumentsArePassedToTheBeanMethod() {
        try (var ctx = context(configs(ArgsCommandConfig.class), BEANS + "args")) {
            var manager = ctx.getBean(ArgsCommandManager.class);
            assertEquals("Command#1(first) ran with state=A", manager.process("first", "A"));
            assertEquals("Command#2(second) ran with state=B", manager.process("second", "B"));
        }
    }

    @Test
    void aFinalClassWithALookupMethodFailsAtStartup() {
        var ex = assertThrowsExactly(BeanCreationException.class,
                () -> new AnnotationConfigApplicationContext(PrototypeCommandConfig.class, FinalClassManager.class));
        assertTrue(ex.getMessage().contains("Cannot subclass final class"), ex.getMessage());
    }

    @Test
    void aFinalLookupMethodIsSilentlyNotOverridden() {
        try (var ctx = new AnnotationConfigApplicationContext(PrototypeCommandConfig.class, FinalMethodManager.class)) {
            var manager = ctx.getBean(FinalMethodManager.class);
            assertTrue(manager.getClass().getName().contains("$$SpringCGLIB$$"), "subclass is generated");
            assertNull(manager.createCommand(), "but the final method runs its own body");
        }
    }

    @Test
    void objectProviderWorksInABeanMethod() {
        try (var ctx = context(configs(PrototypeCommandConfig.class, ProviderConfig.class))) {
            var manager = ctx.getBean(ProviderCommandManager.class);
            assertSame(ProviderCommandManager.class, manager.getClass(), "no subclass needed");
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#2"));
        }
    }

    @Test
    void jakartaProviderReturnsANewPrototypeOnEveryCall() {
        try (var ctx = context(configs(PrototypeCommandConfig.class, ProviderConfig.class))) {
            var manager = ctx.getBean(JakartaProviderCommandManager.class);
            assertTrue(manager.process("A").startsWith("Command#1"));
            assertTrue(manager.process("B").startsWith("Command#2"));
        }
    }

    @Test
    void aPrototypeScopedProxyUsesANewTargetForEveryMethodCall() {
        try (var ctx = context(configs(ScopedProxyConfig.class), BEANS + "stale")) {
            var manager = ctx.getBean(FieldCommandManager.class);
            assertEquals("Command#2(proxied) ran with state=null", manager.process("A"),
                    "setState went to Command#1, execute to Command#2");
            assertTrue(ctx.containsBean("scopedTarget.command"));
        }
    }
}

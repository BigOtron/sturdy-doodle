package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.ctor.CtorA;
import dev.shermuhammad.ioc.beans.ctor.CtorB;
import dev.shermuhammad.ioc.beans.fix.LazyA;
import dev.shermuhammad.ioc.beans.fix.LazyB;
import dev.shermuhammad.ioc.beans.fix.ProviderA;
import dev.shermuhammad.ioc.beans.fix.ProviderB;
import dev.shermuhammad.ioc.beans.mixed.CtorSide;
import dev.shermuhammad.ioc.beans.mixed.SetterSide;
import dev.shermuhammad.ioc.beans.proxy.Ledger;
import dev.shermuhammad.ioc.beans.proxy.Payment;
import dev.shermuhammad.ioc.beans.setter.SetterA;
import dev.shermuhammad.ioc.beans.setter.SetterB;
import dev.shermuhammad.ioc.bpp.EarlyWrapper;
import dev.shermuhammad.ioc.bpp.LateWrapper;
import dev.shermuhammad.ioc.bpp.Proxies;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCurrentlyInCreationException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;

import static org.junit.jupiter.api.Assertions.*;

class CircularDependencyTest {

    /** Registers the classes in this order (bean name = simple name, first letter lower case). */
    private static AnnotationConfigApplicationContext context(Class<?>... classes) {
        var ctx = new AnnotationConfigApplicationContext();
        for (Class<?> c : classes) {
            String name = Character.toLowerCase(c.getSimpleName().charAt(0)) + c.getSimpleName().substring(1);
            ctx.registerBean(name, c);
        }
        return ctx;
    }

    private static BeanCurrentlyInCreationException rootCycleError(Throwable e) {
        return assertInstanceOf(BeanCurrentlyInCreationException.class, NestedExceptionUtils.getMostSpecificCause(e));
    }

    @Test
    void constructorCycleFails() {
        var ctx = context(CtorA.class, CtorB.class);
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        var root = rootCycleError(e);
        assertEquals("ctorA", root.getBeanName());   // the first bean asked for a second time
    }

    @Test
    void setterCycleWorksAndWiresTheSameInstances() {
        try (var ctx = context(SetterA.class, SetterB.class)) {
            ctx.refresh();
            var a = ctx.getBean(SetterA.class);
            var b = ctx.getBean(SetterB.class);
            assertSame(b, a.getB());
            assertSame(a, b.getA());
        }
    }

    @Test
    void setterCycleHandsOutAHalfBuiltBean() {
        try (var ctx = context(SetterA.class, SetterB.class)) {
            ctx.refresh();
            var b = ctx.getBean(SetterB.class);
            assertFalse(b.aWasFinishedWhenInjected());
            assertFalse(b.aWasFinishedInInit());   // B's init callback ran before A got its B
        }
    }

    @Test
    void setterCycleFailsWhenCircularReferencesAreDisallowed() {
        var ctx = context(SetterA.class, SetterB.class);
        ctx.setAllowCircularReferences(false);     // what Spring Boot 2.6+ does by default
        var e = assertThrows(UnsatisfiedDependencyException.class, ctx::refresh);
        assertEquals("setterA", rootCycleError(e).getBeanName());
    }

    @Test
    void mixedCycleFailsWhenTheConstructorSideIsCreatedFirst() {
        var ctx = context(CtorSide.class, SetterSide.class);
        var e = assertThrows(UnsatisfiedDependencyException.class, ctx::refresh);
        assertEquals("ctorSide", rootCycleError(e).getBeanName());
    }

    @Test
    void mixedCycleWorksWhenTheSetterSideIsCreatedFirst() {
        try (var ctx = context(SetterSide.class, CtorSide.class)) {
            ctx.refresh();
            assertSame(ctx.getBean(CtorSide.class), ctx.getBean(SetterSide.class).getCtorSide());
        }
    }

    @Test
    void prototypeCycleAlwaysFails() {
        try (var ctx = context(SetterA.class, SetterB.class)) {
            ctx.getBeanDefinition("setterA").setScope(BeanDefinition.SCOPE_PROTOTYPE);
            ctx.getBeanDefinition("setterB").setScope(BeanDefinition.SCOPE_PROTOTYPE);
            ctx.refresh();                          // prototypes aren't created here
            var e = assertThrows(UnsatisfiedDependencyException.class, () -> ctx.getBean(SetterA.class));
            assertEquals("setterA", rootCycleError(e).getBeanName());
        }
    }

    @Test
    void lazyBreaksAConstructorCycle() {
        try (var ctx = context(LazyA.class, LazyB.class)) {
            ctx.refresh();
            var a = ctx.getBean(LazyA.class);
            assertTrue(Proxies.isProxy(a.getB()));
            assertNotSame(ctx.getBean(LazyB.class), a.getB());   // a proxy, not the bean itself
            assertSame(a, a.getB().getA());                     // ...but calls reach the real bean
        }
    }

    @Test
    void objectProviderBreaksAConstructorCycle() {
        try (var ctx = context(ProviderA.class, ProviderB.class)) {
            ctx.refresh();
            var a = ctx.getBean(ProviderA.class);
            assertSame(ctx.getBean(ProviderB.class), a.getB());
            assertSame(a, a.getB().getA());
        }
    }

    @Test
    void lateWrappingFailsOnABareFactory() {
        var bf = new DefaultListableBeanFactory();
        var autowired = new AutowiredAnnotationBeanPostProcessor();
        autowired.setBeanFactory(bf);
        bf.addBeanPostProcessor(autowired);
        bf.addBeanPostProcessor(new LateWrapper());
        bf.registerBeanDefinition("payment", new RootBeanDefinition(Payment.class));
        bf.registerBeanDefinition("ledger", new RootBeanDefinition(Ledger.class));

        var e = assertThrowsExactly(BeanCurrentlyInCreationException.class, () -> bf.getBean("payment"));
        assertTrue(e.getMessage().contains("has been injected into other beans [ledger] in its raw version"));
    }

    @Test
    void lateWrappingIsRetriedDuringRefresh() {
        // Since 6.2.3, preInstantiateSingletons() logs BeanCurrentlyInCreationException and moves on.
        // Destroying the failed 'payment' also destroyed 'ledger', so 'ledger' is created again,
        // this time first, and the cycle resolves the other way round.
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(LateWrapper.class);
            ctx.registerBean("payment", Payment.class);
            ctx.registerBean("ledger", Ledger.class);
            ctx.refresh();
            Object payment = ctx.getBean("payment");
            assertTrue(Proxies.isProxy(payment));
            assertSame(payment, ctx.getBean(Ledger.class).getPayment());
        }
    }

    @Test
    void earlyAwareWrappingKeepsOneVersion() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(EarlyWrapper.class);
            ctx.registerBean("payment", Payment.class);
            ctx.registerBean("ledger", Ledger.class);
            ctx.refresh();
            Object payment = ctx.getBean("payment");
            assertTrue(Proxies.isProxy(payment));
            assertSame(payment, ctx.getBean(Ledger.class).getPayment());
        }
    }
}

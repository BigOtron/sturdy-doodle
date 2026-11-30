package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.Cart;
import dev.shermuhammad.ioc.beans.Checkout;
import dev.shermuhammad.ioc.beans.Ids;
import dev.shermuhammad.ioc.beans.Left;
import dev.shermuhammad.ioc.beans.Order;
import dev.shermuhammad.ioc.beans.PaymentClient;
import dev.shermuhammad.ioc.beans.PriceCalculator;
import dev.shermuhammad.ioc.beans.ReceiptPrinter;
import dev.shermuhammad.ioc.beans.Right;
import dev.shermuhammad.ioc.beans.Session;
import dev.shermuhammad.ioc.beans.Token;
import dev.shermuhammad.ioc.config.BrokenConfig;
import dev.shermuhammad.ioc.config.CheckoutConfig;
import dev.shermuhammad.ioc.config.PricingConfig;
import dev.shermuhammad.ioc.config.ShopConfig;
import dev.shermuhammad.ioc.support.CallCounter;
import dev.shermuhammad.ioc.support.PrototypeTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.BeanCurrentlyInCreationException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.core.NestedExceptionUtils;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrototypeScopeTest {

    @BeforeEach
    void reset() {
        Ids.reset();
        Session.resetDestroyed();
    }

    // ---- 1. a new instance per request ------------------------------------------------------

    @Test
    void everyGetBeanCreatesANewInstance() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            assertNotSame(ctx.getBean("cart"), ctx.getBean("cart"));
            assertTrue(ctx.isPrototype("cart"));
            assertFalse(ctx.isSingleton("cart"));
            assertFalse(ctx.getBeanFactory().containsSingleton("cart"));
        }
    }

    @Test
    void prototypesAreNotPreInstantiated() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            assertEquals(0, Ids.count(Cart.class));
            assertEquals(0, Ids.count(Order.class));
        }
    }

    @Test
    void eachInjectionPointGetsItsOwnInstance() {
        try (var ctx = new AnnotationConfigApplicationContext(CheckoutConfig.class)) {
            var checkout = ctx.getBean(Checkout.class);
            assertNotSame(checkout.first(), checkout.second());
            assertEquals(2, Ids.count(Token.class));
        }
    }

    @Test
    void nestedPrototypeIsAlsoNewEachTime() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            assertNotSame(ctx.getBean(Order.class).cart(), ctx.getBean(Order.class).cart());
        }
    }

    @Configuration
    static class ArgsConfig {
        @Bean
        @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
        String greeting(String name) {
            return "Hello, " + name;
        }
    }

    @Test
    void getBeanWithArgumentsPassesThemToTheFactoryMethod() {
        try (var ctx = new AnnotationConfigApplicationContext(ArgsConfig.class)) {
            assertEquals("Hello, alice", ctx.getBean("greeting", "alice"));
            assertEquals("Hello, bob", ctx.getBean("greeting", "bob"));
        }
    }

    // ---- 2. doGetBean internals -------------------------------------------------------------

    /** Created by two threads at once: each waits inside its constructor for the other. */
    static class Slow {
        static final CyclicBarrier BOTH_INSIDE = new CyclicBarrier(2);

        Slow() throws Exception {
            BOTH_INSIDE.await(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void inCreationMarkerIsPerThreadSoConcurrentCreationIsNotACycle() throws Exception {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("slow", Slow.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_PROTOTYPE));
            ctx.refresh();
            var pool = Executors.newFixedThreadPool(2);
            try {
                var a = pool.submit(() -> ctx.getBean(Slow.class));
                var b = pool.submit(() -> ctx.getBean(Slow.class));
                // a shared "in creation" set would make the second thread throw BeanCurrentlyInCreationException
                assertNotSame(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS));
            } finally {
                pool.shutdownNow();
            }
        }
    }

    // ---- 3. full creation lifecycle ---------------------------------------------------------

    @Test
    void initCallbacksRunForEveryInstance() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            for (int i = 0; i < 3; i++) {
                assertEquals(List.of("@PostConstruct", "afterPropertiesSet"), ctx.getBean(Cart.class).callbacks());
            }
        }
    }

    @Test
    void everyInstanceIsProxiedButTheInterceptorIsShared() {
        try (var ctx = new AnnotationConfigApplicationContext(PricingConfig.class)) {
            var first = ctx.getBean(PriceCalculator.class);
            var second = ctx.getBean(PriceCalculator.class);
            assertTrue(AopUtils.isAopProxy(first));
            assertNotSame(first, second);
            assertEquals(1, first.id());
            assertEquals(2, second.id());
            first.price(1);
            second.price(1);
            assertEquals(2, ctx.getBean(CallCounter.class).calls());
        }
    }

    // ---- 4. destruction -----------------------------------------------------------------------

    @Test
    void closeDoesNotDestroyPrototypes() {
        Cart cart;
        ReceiptPrinter printer;
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            cart = ctx.getBean(Cart.class);
            printer = ctx.getBean(ReceiptPrinter.class);
        }
        assertTrue(printer.destroyed());
        assertEquals(List.of("@PostConstruct", "afterPropertiesSet"), cart.callbacks());
    }

    @Test
    void destroyBeanWithoutNameSkipsTheCustomDestroyMethod() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            var cart = ctx.getBean(Cart.class);
            ctx.getBeanFactory().destroyBean(cart);
            assertEquals(List.of("@PostConstruct", "afterPropertiesSet", "@PreDestroy", "DisposableBean.destroy"),
                    cart.callbacks());
        }
    }

    @Test
    void destroyBeanWithNameRunsEveryDestroyCallback() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            var cart = ctx.getBean(Cart.class);
            ctx.getBeanFactory().destroyBean("cart", cart);
            assertEquals(List.of("@PostConstruct", "afterPropertiesSet", "@PreDestroy", "DisposableBean.destroy",
                    "release (destroyMethod)"), cart.callbacks());
        }
    }

    @Test
    void destroyScopedBeanRefusesPrototypes() {
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            assertThrowsExactly(IllegalArgumentException.class,
                    () -> ctx.getBeanFactory().destroyScopedBean("cart"));
        }
    }

    // ---- 5. failure on first use --------------------------------------------------------------

    @Test
    void brokenPrototypeFailsOnlyOnFirstUse() {
        try (var ctx = new AnnotationConfigApplicationContext(BrokenConfig.class)) {
            assertEquals(0, Ids.count(PaymentClient.class));
            var ex = assertThrowsExactly(BeanCreationException.class, () -> ctx.getBean(PaymentClient.class));
            assertInstanceOf(IllegalStateException.class, NestedExceptionUtils.getMostSpecificCause(ex));
            // and again on every later request: nothing is cached, not even the failure
            assertThrows(BeanCreationException.class, () -> ctx.getBean(PaymentClient.class));
            assertEquals(2, Ids.count(PaymentClient.class));
        }
    }

    @Configuration
    static class EagerHolderConfig {
        @Bean
        Object holder(PaymentClient client) {
            return client;
        }
    }

    @Test
    void brokenPrototypeInjectedIntoASingletonFailsAtStartup() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.register(BrokenConfig.class, EagerHolderConfig.class);
        var ex = assertThrows(BeanCreationException.class, ctx::refresh);
        assertInstanceOf(IllegalStateException.class, NestedExceptionUtils.getMostSpecificCause(ex));
    }

    // ---- 6. prototype held by a singleton -----------------------------------------------------

    @Test
    void singletonKeepsTheSameTwoInstancesForever() {
        try (var ctx = new AnnotationConfigApplicationContext(CheckoutConfig.class)) {
            var checkout = ctx.getBean(Checkout.class);
            var first = checkout.first();
            for (int i = 0; i < 1000; i++) {
                assertSame(first, checkout.first());
            }
            assertEquals(2, Ids.count(Token.class));
        }
    }

    @Test
    void objectProviderCreatesANewInstanceOnEveryCall() {
        try (var ctx = new AnnotationConfigApplicationContext(CheckoutConfig.class)) {
            var checkout = ctx.getBean(Checkout.class);
            assertNotSame(checkout.fresh(), checkout.fresh());
            assertEquals(4, Ids.count(Token.class));
        }
    }

    /** Counts its own calls; behind a scoped proxy every call lands on a new target. */
    static class Counter {
        static final AtomicInteger CREATED = new AtomicInteger();
        private int value;

        Counter() {
            CREATED.incrementAndGet();
        }

        public void increment() {
            value++;
        }

        public int value() {
            return value;
        }
    }

    @Configuration
    static class ScopedProxyConfig {
        @Bean
        @Scope(value = ConfigurableBeanFactory.SCOPE_PROTOTYPE, proxyMode = ScopedProxyMode.TARGET_CLASS)
        Counter counter() {
            return new Counter();
        }
    }

    @Test
    void scopedProxyOverAPrototypeCreatesATargetPerMethodCall() {
        try (var ctx = new AnnotationConfigApplicationContext(ScopedProxyConfig.class)) {
            var counter = ctx.getBean(Counter.class);
            int before = Counter.CREATED.get();
            counter.increment();
            counter.increment();
            assertEquals(0, counter.value()); // three calls, three different targets
            assertEquals(before + 3, Counter.CREATED.get());
        }
    }

    // ---- 7. cycles ----------------------------------------------------------------------------

    @Test
    void prototypeCycleFailsEvenWithSetterInjection() {
        try (var ctx = new AnnotationConfigApplicationContext(Left.class, Right.class)) {
            var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, () -> ctx.getBean(Left.class));
            var root = assertInstanceOf(BeanCurrentlyInCreationException.class,
                    NestedExceptionUtils.getMostSpecificCause(ex));
            assertEquals("left", root.getBeanName());
        }
    }

    @Test
    void theSameCycleBetweenSingletonsWorks() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(Left.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_SINGLETON));
            ctx.registerBean(Right.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_SINGLETON));
            ctx.refresh();
            var left = ctx.getBean(Left.class);
            assertSame(left, left.right().left());
        }
    }

    @Test
    void singletonToPrototypeCycleWorksWhenTheSingletonIsCreatedFirst() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(Left.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_SINGLETON));
            ctx.registerBean(Right.class); // keeps @Scope("prototype")
            ctx.refresh();
            var left = ctx.getBean(Left.class);
            assertSame(left, left.right().left()); // the prototype got the early singleton reference
        }
    }

    // ---- 8. tracking post-processor -----------------------------------------------------------

    private static AnnotationConfigApplicationContext trackerContext(boolean weak) {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("tracker", PrototypeTracker.class, () -> new PrototypeTracker(weak));
        ctx.registerBean("session", Session.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_PROTOTYPE));
        ctx.refresh();
        return ctx;
    }

    @Test
    void strongTrackerDestroysEveryPrototypeButKeepsThemAllAlive() throws Exception {
        try (var ctx = trackerContext(false)) {
            for (int i = 0; i < 1000; i++) {
                ctx.getBean(Session.class);
            }
            System.gc();
            assertEquals(1000, ctx.getBean(PrototypeTracker.class).alive());
        }
        assertEquals(1000, Session.destroyed());
    }

    @Test
    void weakTrackerLetsPrototypesBeCollectedAndThenCannotDestroyThem() throws Exception {
        try (var ctx = trackerContext(true)) {
            for (int i = 0; i < 1000; i++) {
                ctx.getBean(Session.class);
            }
            var tracker = ctx.getBean(PrototypeTracker.class);
            for (int i = 0; i < 50 && tracker.alive() > 0; i++) {
                System.gc();
                Thread.sleep(20);
            }
            assertEquals(0, tracker.alive());
        }
        assertEquals(0, Session.destroyed());
    }
}

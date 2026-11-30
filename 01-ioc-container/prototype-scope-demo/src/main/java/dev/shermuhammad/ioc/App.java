package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.Cart;
import dev.shermuhammad.ioc.beans.Checkout;
import dev.shermuhammad.ioc.beans.Ids;
import dev.shermuhammad.ioc.beans.Left;
import dev.shermuhammad.ioc.beans.Order;
import dev.shermuhammad.ioc.beans.PaymentClient;
import dev.shermuhammad.ioc.beans.PriceCalculator;
import dev.shermuhammad.ioc.beans.Right;
import dev.shermuhammad.ioc.beans.Session;
import dev.shermuhammad.ioc.beans.Token;
import dev.shermuhammad.ioc.config.BrokenConfig;
import dev.shermuhammad.ioc.config.CheckoutConfig;
import dev.shermuhammad.ioc.config.PricingConfig;
import dev.shermuhammad.ioc.config.ShopConfig;
import dev.shermuhammad.ioc.support.CallCounter;
import dev.shermuhammad.ioc.support.PrototypeTracker;
import dev.shermuhammad.ioc.support.TracingBeanFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;

public class App {

    public static void main(String[] args) throws Exception {
        newInstancePerRequest();
        insideDoGetBean();
        fullCreationLifecycle();
        noDestructionOnClose();
        failsOnFirstUse();
        prototypeInsideSingleton();
        prototypeCycle();
        trackerPostProcessor();
    }

    static void newInstancePerRequest() {
        System.out.println("== 1. A new instance for every request ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(ShopConfig.class)) {
            System.out.println("Carts created by refresh()    = " + Ids.count(Cart.class) + "  (prototypes are not pre-instantiated)");
            System.out.println("isPrototype(cart)             = " + ctx.isPrototype("cart"));
            System.out.println("getBean(Cart.class) twice:");
            var a = ctx.getBean(Cart.class);
            var b = ctx.getBean(Cart.class);
            System.out.println("same instance?                " + (a == b) + "  (" + a + " vs " + b + ")");
            System.out.println("containsSingleton(cart)       = " + ctx.getBeanFactory().containsSingleton("cart") + "  (nothing is cached)");
            System.out.println("close():");
        }
        System.out.println();
    }

    static void insideDoGetBean() {
        System.out.println("== 2. Inside doGetBean: the prototype branch ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(new TracingBeanFactory())) {
            ctx.register(ShopConfig.class);
            System.out.println("refresh():");
            ctx.refresh();
            System.out.println("getBean(Order.class):");
            Order order = ctx.getBean(Order.class);
            System.out.println("  -> " + order + " with " + order.cart());
            System.out.println("close():");
        }
        System.out.println();
    }

    static void fullCreationLifecycle() {
        System.out.println("== 3. Every instance gets the full creation lifecycle ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(PricingConfig.class)) {
            System.out.println("getBean(PriceCalculator.class) #1:");
            var first = ctx.getBean(PriceCalculator.class);
            System.out.println("getBean(PriceCalculator.class) #2:");
            var second = ctx.getBean(PriceCalculator.class);
            System.out.println("same proxy?                   " + (first == second));
            first.price(100);
            second.price(100);
            System.out.println("interceptor instances         = 1 (callCounter is a singleton), calls = "
                    + ctx.getBean(CallCounter.class).calls());
        }
        System.out.println();
    }

    static void noDestructionOnClose() {
        System.out.println("== 4. The container does not destroy prototypes ==");
        Ids.reset();
        var ctx = new AnnotationConfigApplicationContext(ShopConfig.class);
        var bf = ctx.getBeanFactory();
        var a = ctx.getBean(Cart.class);
        var b = ctx.getBean(Cart.class);
        var c = ctx.getBean(Cart.class);
        System.out.println("bf.destroyBean(" + a + ")  // AutowireCapableBeanFactory.destroyBean(Object)");
        bf.destroyBean(a);
        System.out.println("bf.destroyBean(\"cart\", " + b + ")  // ConfigurableBeanFactory.destroyBean(String, Object)");
        bf.destroyBean("cart", b);
        System.out.println("ctx.close() with " + c + " still alive:");
        ctx.close();
        System.out.println("callbacks on " + c + " = " + c.callbacks());
        System.out.println();
    }

    static void failsOnFirstUse() {
        System.out.println("== 5. A broken prototype fails on first use, not at startup ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(BrokenConfig.class)) {
            System.out.println("refresh() succeeded, PaymentClient attempts = " + Ids.count(PaymentClient.class));
            try {
                ctx.getBean(PaymentClient.class);
            } catch (BeansException ex) {
                System.out.println("getBean(PaymentClient.class) -> " + ex.getClass().getSimpleName());
                System.out.println("  root cause: " + NestedExceptionUtils.getMostSpecificCause(ex));
            }
        }
        System.out.println();
    }

    static void prototypeInsideSingleton() {
        System.out.println("== 6. Pitfall: a prototype injected into a singleton ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(CheckoutConfig.class)) {
            var checkout = ctx.getBean(Checkout.class);
            System.out.println("first, second fields          = " + checkout.first() + ", " + checkout.second());
            System.out.println("Tokens after refresh()        = " + Ids.count(Token.class));
            for (int i = 0; i < 1000; i++) {
                checkout.first();
                checkout.second();
            }
            System.out.println("after 1000 calls of each      = " + Ids.count(Token.class) + "  (fields still "
                    + checkout.first() + ", " + checkout.second() + ")");
            for (int i = 0; i < 1000; i++) {
                checkout.fresh();
            }
            System.out.println("after 1000 provider calls     = " + Ids.count(Token.class) + "  (ObjectProvider asks the container each time)");
        }
        System.out.println();
    }

    static void prototypeCycle() {
        System.out.println("== 7. Pitfall: a cycle between prototypes ==");
        try (var ctx = new AnnotationConfigApplicationContext(Left.class, Right.class)) {
            System.out.println("refresh() succeeded (nothing was created yet)");
            try {
                ctx.getBean(Left.class);
            } catch (BeansException ex) {
                System.out.println("getBean(Left.class) -> " + ex.getClass().getSimpleName());
                System.out.println("  root cause: " + NestedExceptionUtils.getMostSpecificCause(ex));
            }
        }
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(Left.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_SINGLETON));
            ctx.registerBean(Right.class, bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_SINGLETON));
            ctx.refresh();
            var left = ctx.getBean(Left.class);
            System.out.println("same classes as singletons: left.right().left() == left? " + (left.right().left() == left));
        }
        System.out.println();
    }

    static void trackerPostProcessor() throws InterruptedException {
        System.out.println("== 8. Pitfall: a BeanPostProcessor that tracks prototypes ==");
        for (boolean weak : new boolean[] {false, true}) {
            Ids.reset();
            Session.resetDestroyed();
            System.out.println(weak ? "weak references:" : "strong references:");
            try (var ctx = new AnnotationConfigApplicationContext()) {
                ctx.registerBean("tracker", PrototypeTracker.class, () -> new PrototypeTracker(weak));
                ctx.registerBean("session", Session.class,
                        bd -> bd.setScope(ConfigurableBeanFactory.SCOPE_PROTOTYPE));
                ctx.refresh();
                var tracker = ctx.getBean(PrototypeTracker.class);
                for (int i = 0; i < 10_000; i++) {
                    ctx.getBean(Session.class); // used and dropped by the caller
                }
                gc(tracker);
                System.out.println("  sessions created            = " + Ids.count(Session.class));
                System.out.println("  still reachable after GC    = " + tracker.alive());
            }
            System.out.println("  @PreDestroy ran on close    = " + Session.destroyed());
        }
    }

    private static void gc(PrototypeTracker tracker) throws InterruptedException {
        for (int i = 0; i < 20 && tracker.alive() > 0; i++) {
            System.gc();
            Thread.sleep(20);
        }
    }
}

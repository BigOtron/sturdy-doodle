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
import dev.shermuhammad.ioc.bpp.EarlyReferenceLogger;
import dev.shermuhammad.ioc.bpp.EarlyWrapper;
import dev.shermuhammad.ioc.bpp.LateWrapper;
import dev.shermuhammad.ioc.bpp.Proxies;
import java.util.function.Consumer;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. Constructor cycle: CtorA(CtorB), CtorB(CtorA) ==");
        tryRefresh(ctx -> {
            ctx.registerBean("ctorA", CtorA.class);
            ctx.registerBean("ctorB", CtorB.class);
        });

        System.out.println();
        System.out.println("== 2. Setter cycle: SetterA.setB(..), SetterB.setA(..) ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(EarlyReferenceLogger.class);
            ctx.registerBean("setterA", SetterA.class);
            ctx.registerBean("setterB", SetterB.class);
            ctx.refresh();
            var a = ctx.getBean(SetterA.class);
            var b = ctx.getBean(SetterB.class);
            System.out.println("refresh() OK");
            System.out.println("a.getB() == b             : " + (a.getB() == b));
            System.out.println("b.getA() == a             : " + (b.getA() == a));
            System.out.println("B saw a finished A in init: " + b.aWasFinishedInInit());
        }

        System.out.println();
        System.out.println("== 3. Same setter cycle, setAllowCircularReferences(false) ==");
        tryRefresh(ctx -> {
            ctx.setAllowCircularReferences(false);
            ctx.registerBean("setterA", SetterA.class);
            ctx.registerBean("setterB", SetterB.class);
        });

        System.out.println();
        System.out.println("== 4. Mixed cycle: the order of creation decides ==");
        System.out.println("-- ctorSide created first:");
        tryRefresh(ctx -> {
            ctx.registerBean("ctorSide", CtorSide.class);
            ctx.registerBean("setterSide", SetterSide.class);
        });
        System.out.println("-- setterSide created first:");
        tryRefresh(ctx -> {
            ctx.registerBean("setterSide", SetterSide.class);
            ctx.registerBean("ctorSide", CtorSide.class);
        });

        System.out.println();
        System.out.println("== 5. Fixing a constructor cycle ==");
        System.out.println("-- @Lazy:");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("lazyA", LazyA.class);
            ctx.registerBean("lazyB", LazyB.class);
            ctx.refresh();
            var a = ctx.getBean(LazyA.class);
            System.out.println("a.getB() is a proxy       : " + Proxies.isProxy(a.getB()));
            System.out.println("a.getB().hello()          : " + a.getB().hello());
            System.out.println("a.getB().getA() == a      : " + (a.getB().getA() == a));
        }
        System.out.println("-- ObjectProvider:");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("providerA", ProviderA.class);
            ctx.registerBean("providerB", ProviderB.class);
            ctx.refresh();
            var a = ctx.getBean(ProviderA.class);
            System.out.println("a.getB() == bean providerB: " + (a.getB() == ctx.getBean(ProviderB.class)));
            System.out.println("a.getB().getA() == a      : " + (a.getB().getA() == a));
        }

        System.out.println();
        System.out.println("== 6. Trap: a setter cycle plus a proxy ==");
        System.out.println("-- plain BeanPostProcessor that wraps after init:");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(LateWrapper.class);
            ctx.registerBean("payment", Payment.class);
            ctx.registerBean("ledger", Ledger.class);
            ctx.refresh();
            var payment = ctx.getBean("payment");
            var ledger = ctx.getBean(Ledger.class);
            System.out.println("refresh() OK (the first failure was only logged at INFO)");
            System.out.println("getBean(payment) is proxy : " + Proxies.isProxy(payment));
            System.out.println("ledger holds that proxy   : " + (ledger.getPayment() == payment));
        }
        System.out.println("-- SmartInstantiationAwareBeanPostProcessor that also wraps the early reference:");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(EarlyWrapper.class);
            ctx.registerBean("payment", Payment.class);
            ctx.registerBean("ledger", Ledger.class);
            ctx.refresh();
            var payment = ctx.getBean("payment");
            var ledger = ctx.getBean(Ledger.class);
            System.out.println("getBean(payment) is proxy : " + Proxies.isProxy(payment));
            System.out.println("ledger holds that proxy   : " + (ledger.getPayment() == payment));
        }
    }

    /** Registers beans, calls refresh(), and prints the root cause if it fails. */
    private static void tryRefresh(Consumer<AnnotationConfigApplicationContext> setup) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            setup.accept(ctx);
            ctx.refresh();
            System.out.println("refresh() OK");
        } catch (RuntimeException e) {
            Throwable root = NestedExceptionUtils.getMostSpecificCause(e);
            System.out.println("refresh() FAILED");
            System.out.println("  thrown    : " + e.getClass().getSimpleName());
            System.out.println("  root cause: " + root.getClass().getSimpleName());
            System.out.println("  message   : " + root.getMessage());
        }
    }
}

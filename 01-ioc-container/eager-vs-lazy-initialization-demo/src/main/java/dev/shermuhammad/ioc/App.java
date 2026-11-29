package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.basic.Car;
import dev.shermuhammad.ioc.beans.basic.Engine;
import dev.shermuhammad.ioc.beans.basic.StartupCheck;
import dev.shermuhammad.ioc.beans.broken.InvoiceService;
import dev.shermuhammad.ioc.beans.broken.ReportClient;
import dev.shermuhammad.ioc.beans.lazy.HeavyIndex;
import dev.shermuhammad.ioc.beans.lazy.LazyCache;
import dev.shermuhammad.ioc.beans.lazy.SearchPage;
import dev.shermuhammad.ioc.beans.lazy.Warmup;
import dev.shermuhammad.ioc.beans.ready.Shop;
import dev.shermuhammad.ioc.beans.ready.Warehouse;
import dev.shermuhammad.ioc.bfpp.LazyByDefault;
import dev.shermuhammad.ioc.bpp.LifecycleLogger;
import java.util.function.Consumer;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. A bare DefaultListableBeanFactory is lazy ==");
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("engine", new RootBeanDefinition(Engine.class));
        System.out.println("registered 'engine', nothing created yet");
        System.out.println("calling getBean(\"engine\"):");
        bf.getBean("engine");
        System.out.println("-- same definition, then preInstantiateSingletons():");
        var bf2 = new DefaultListableBeanFactory();
        bf2.registerBeanDefinition("engine", new RootBeanDefinition(Engine.class));
        bf2.preInstantiateSingletons();

        System.out.println();
        System.out.println("== 2. An ApplicationContext pre-instantiates singletons in refresh() ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("car", Car.class);       // registered first, but needs engine
            ctx.registerBean("engine", Engine.class);
            System.out.println("refresh() start");
            ctx.refresh();
            System.out.println("refresh() done");
            int before = Log.events().size();
            ctx.getBean(Car.class);
            System.out.println("getBean(car) created new objects: " + (Log.events().size() > before));
        }

        System.out.println();
        System.out.println("== 3. A bean with a missing property ==");
        System.out.println("-- eager (default):");
        tryRefresh(ctx -> ctx.registerBean("reportClient", ReportClient.class), "reportClient");
        System.out.println("-- lazy:");
        tryRefresh(ctx -> ctx.registerBean("reportClient", ReportClient.class, bd -> bd.setLazyInit(true)),
                "reportClient");

        System.out.println();
        System.out.println("== 4. A reference to a bean that does not exist ==");
        System.out.println("-- eager (default):");
        tryRefresh(ctx -> ctx.registerBean("invoiceService", InvoiceService.class), "invoiceService");
        System.out.println("-- lazy:");
        tryRefresh(ctx -> ctx.registerBean("invoiceService", InvoiceService.class, bd -> bd.setLazyInit(true)),
                "invoiceService");

        System.out.println();
        System.out.println("== 5. Lazy by default (what spring.main.lazy-initialization=true does) ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.addBeanFactoryPostProcessor(new LazyByDefault());
            ctx.registerBean("car", Car.class);
            ctx.registerBean("engine", Engine.class);
            ctx.registerBean("startupCheck", StartupCheck.class);
            System.out.println("refresh() start");
            ctx.refresh();
            System.out.println("refresh() done");
            System.out.println("calling getBean(Car.class):");
            ctx.getBean(Car.class);
        }

        System.out.println();
        System.out.println("== 6. Trap: an eager bean pulls a lazy bean in at startup ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("warmup", Warmup.class);
            ctx.registerBean("lazyCache", LazyCache.class);
            System.out.println("refresh() start");
            ctx.refresh();
            System.out.println("refresh() done");
            System.out.println("lazyCache is marked lazy: " + ctx.getBeanDefinition("lazyCache").isLazyInit());
        }

        System.out.println();
        System.out.println("== 7. @Lazy on the injection point keeps it lazy ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("searchPage", SearchPage.class);
            ctx.registerBean("heavyIndex", HeavyIndex.class);
            System.out.println("refresh() start");
            ctx.refresh();
            System.out.println("refresh() done");
            var page = ctx.getBean(SearchPage.class);
            System.out.println("page.getIndex() is a proxy: " + AopUtils.isAopProxy(page.getIndex()));
            System.out.println("calling page.getIndex().size():");
            System.out.println("size = " + page.getIndex().size());
        }

        System.out.println();
        System.out.println("== 8. A collaborator is fully configured before it is injected ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(LifecycleLogger.class);
            ctx.registerBean("shop", Shop.class);
            ctx.registerBean("warehouse", Warehouse.class, bd -> bd.setInitMethodName("open"));
            ctx.refresh();
            System.out.println("shop saw an open warehouse: " + ctx.getBean(Shop.class).warehouseWasOpenWhenInjected());
        }
    }

    /** Registers beans, calls refresh(), then getBean(name), and reports where it failed, if anywhere. */
    private static void tryRefresh(Consumer<AnnotationConfigApplicationContext> setup, String name) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            setup.accept(ctx);
            try {
                ctx.refresh();
                System.out.println("refresh()   OK");
            } catch (RuntimeException e) {
                report("refresh()  ", e);
                return;
            }
            try {
                ctx.getBean(name);
                System.out.println("getBean(..) OK");
            } catch (RuntimeException e) {
                report("getBean(..)", e);
            }
        }
    }

    private static void report(String step, RuntimeException e) {
        Throwable root = NestedExceptionUtils.getMostSpecificCause(e);
        System.out.println(step + " FAILED: " + e.getClass().getSimpleName());
        System.out.println("  root cause: " + root.getClass().getSimpleName() + ": " + root.getMessage());
    }
}

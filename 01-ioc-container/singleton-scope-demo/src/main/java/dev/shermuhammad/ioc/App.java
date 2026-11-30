package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.AuditClock;
import dev.shermuhammad.ioc.beans.AuditLog;
import dev.shermuhammad.ioc.beans.GreetingService;
import dev.shermuhammad.ioc.beans.Ids;
import dev.shermuhammad.ioc.beans.JvmSingleton;
import dev.shermuhammad.ioc.beans.OrderRepository;
import dev.shermuhammad.ioc.beans.OrderService;
import dev.shermuhammad.ioc.beans.ReportGenerator;
import dev.shermuhammad.ioc.beans.SimpleDataSource;
import dev.shermuhammad.ioc.beans.Task;
import dev.shermuhammad.ioc.beans.TaskRunner;
import dev.shermuhammad.ioc.config.FullConfig;
import dev.shermuhammad.ioc.config.LifecycleConfig;
import dev.shermuhammad.ioc.config.LiteComponent;
import dev.shermuhammad.ioc.config.NoProxyConfig;
import dev.shermuhammad.ioc.config.PerContainerConfig;
import dev.shermuhammad.ioc.config.TaskConfig;
import dev.shermuhammad.ioc.config.TwoDataSourcesConfig;
import dev.shermuhammad.ioc.support.TracingBeanFactory;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class App {

    public static void main(String[] args) throws Exception {
        perBeanDefinition();
        perContainer();
        registryInternals();
        destructionOrder();
        registerSingleton();
        sharedMutableState();
        prototypeInsideSingleton();
        configurationModes();
    }

    static void perBeanDefinition() {
        System.out.println("== 1. One instance per bean definition, not per class ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(TwoDataSourcesConfig.class)) {
            var orders = ctx.getBean("ordersDataSource", SimpleDataSource.class);
            var reports = ctx.getBean("reportsDataSource", SimpleDataSource.class);
            System.out.println("names for SimpleDataSource    = " + Arrays.toString(ctx.getBeanNamesForType(SimpleDataSource.class)));
            System.out.println("getBean(orders) twice same?   " + (orders == ctx.getBean("ordersDataSource")));
            System.out.println("orders == reports?            " + (orders == reports));
            System.out.println("instances of the class        = " + Ids.count(SimpleDataSource.class));
            try {
                ctx.getBean(SimpleDataSource.class);
            } catch (NoUniqueBeanDefinitionException ex) {
                System.out.println("getBean(SimpleDataSource.class) -> " + ex.getClass().getSimpleName());
                System.out.println("  message: " + ex.getMessage());
            }
            System.out.println("close():");
        }
        System.out.println();
    }

    static void perContainer() {
        System.out.println("== 2. One instance per container, not per JVM ==");
        Ids.reset();
        try (var first = new AnnotationConfigApplicationContext(PerContainerConfig.class);
             var second = new AnnotationConfigApplicationContext(PerContainerConfig.class)) {
            var a = first.getBean(SimpleDataSource.class);
            var b = second.getBean(SimpleDataSource.class);
            System.out.println("first  context: " + a);
            System.out.println("second context: " + b);
            System.out.println("same SimpleDataSource?        " + (a == b));
            System.out.println("same JvmSingleton?            " + (first.getBean(JvmSingleton.class) == second.getBean(JvmSingleton.class))
                    + "  (the class enforces it, not Spring)");
            System.out.println("close() both:");
        }
        System.out.println();
    }

    static void registryInternals() throws Exception {
        System.out.println("== 3. Inside DefaultSingletonBeanRegistry ==");
        Ids.reset();
        var factory = new TracingBeanFactory();
        try (var ctx = new AnnotationConfigApplicationContext(factory)) {
            ctx.register(LifecycleConfig.class);
            System.out.println("refresh():");
            ctx.refresh();
            System.out.println("refresh() returned");
            System.out.println("singletonLock                 = " + lockOf(factory).getClass().getSimpleName());
            System.out.println("containsSingleton(orderService)    = " + factory.containsSingleton("orderService"));
            System.out.println("containsSingleton(reportGenerator) = " + factory.containsSingleton("reportGenerator") + "  (@Lazy)");
            System.out.println("getBean(ReportGenerator.class):");
            var report = ctx.getBean(ReportGenerator.class);
            System.out.println("containsSingleton(reportGenerator) = " + factory.containsSingleton("reportGenerator"));
            System.out.println("getBean again, same?          " + (report == ctx.getBean(ReportGenerator.class))
                    + "  (cache hit: no before/after lines)");
            System.out.println("close():");
        }
        System.out.println();
    }

    static Object lockOf(DefaultSingletonBeanRegistry registry) throws Exception {
        Field field = DefaultSingletonBeanRegistry.class.getDeclaredField("singletonLock");
        field.setAccessible(true);
        return field.get(registry);
    }

    static void destructionOrder() {
        System.out.println("== 4. Destruction: dependents go first ==");
        Ids.reset();
        var ctx = new AnnotationConfigApplicationContext(LifecycleConfig.class);
        var bf = ctx.getDefaultListableBeanFactory();
        System.out.println("getDependentBeans(dataSource)      = " + Arrays.toString(bf.getDependentBeans("dataSource")));
        System.out.println("getDependentBeans(orderRepository) = " + Arrays.toString(bf.getDependentBeans("orderRepository")));
        System.out.println("getDependentBeans(lifecycleConfig) = " + Arrays.toString(bf.getDependentBeans("lifecycleConfig")));
        System.out.println("destroySingleton(dataSource) only:");
        bf.destroySingleton("dataSource");
        System.out.println("containsSingleton(orderService)    = " + bf.containsSingleton("orderService"));
        System.out.println("containsSingleton(lifecycleConfig) = " + bf.containsSingleton("lifecycleConfig"));
        System.out.println("getBean(OrderService.class) again:");
        System.out.println("  -> " + ctx.getBean(OrderService.class) + " (rebuilt: the definition is still there)");
        System.out.println("close():");
        ctx.close();
        System.out.println();
    }

    static void registerSingleton() {
        System.out.println("== 5. registerSingleton(..) vs registerBean(..) ==");
        Ids.reset();
        var manual = new AuditClock();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().registerSingleton("auditClock", manual);
            ctx.registerBean(AuditLog.class);
            ctx.refresh();
            var bf = ctx.getBeanFactory();
            System.out.println("registerSingleton(auditClock, " + manual + "):");
            System.out.println("  containsBean           = " + ctx.containsBean("auditClock"));
            System.out.println("  containsBeanDefinition = " + ctx.containsBeanDefinition("auditClock"));
            System.out.println("  injected into AuditLog? " + (ctx.getBean(AuditLog.class).clock() == manual));
            System.out.println("  @PostConstruct ran?    " + manual.initialized());
            try {
                bf.getBeanDefinition("auditClock");
            } catch (NoSuchBeanDefinitionException ex) {
                System.out.println("  getBeanDefinition      -> " + ex.getClass().getSimpleName());
            }
            System.out.println("close():");
        }
        System.out.println("  @PreDestroy ran?       " + manual.destroyed());

        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("auditClock", AuditClock.class, AuditClock::new);
            System.out.println("registerBean(auditClock, AuditClock::new), refresh():");
            ctx.refresh();
            var clock = ctx.getBean(AuditClock.class);
            System.out.println("  @PostConstruct ran?    " + clock.initialized());
            System.out.println("close():");
        }
        System.out.println();
    }

    static void sharedMutableState() throws Exception {
        System.out.println("== 6. Pitfall: mutable state in a singleton ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(GreetingService.class);
            ctx.refresh();
            var service = ctx.getBean(GreetingService.class);
            System.out.println("field version:  " + Arrays.toString(interleave(service, false)));
            System.out.println("local version:  " + Arrays.toString(interleave(service, true)));
        }
        System.out.println();
    }

    /**
     * Forces the bad interleaving: alice sets the field, then waits until bob has set it too,
     * then reads it. Deterministic, so the race shows up on every run.
     */
    static String[] interleave(GreetingService service, boolean safe) throws Exception {
        var aliceHasSet = new CountDownLatch(1);
        var bobHasSet = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> alice = pool.submit(() -> call(service, safe, "alice", () -> {
                aliceHasSet.countDown();
                await(bobHasSet);
            }));
            Future<String> bob = pool.submit(() -> {
                await(aliceHasSet);
                return call(service, safe, "bob", bobHasSet::countDown);
            });
            return new String[] {"alice got \"" + alice.get() + "\"", "bob got \"" + bob.get() + "\""};
        } finally {
            pool.shutdown();
        }
    }

    private static String call(GreetingService service, boolean safe, String user, Runnable hook) {
        return safe ? service.greetSafely(user, hook) : service.greet(user, hook);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    static void prototypeInsideSingleton() {
        System.out.println("== 7. Pitfall: a prototype held by a singleton ==");
        Ids.reset();
        try (var ctx = new AnnotationConfigApplicationContext(TaskConfig.class)) {
            var runner = ctx.getBean(TaskRunner.class);
            System.out.println("runner.task() twice           = " + runner.task() + ", " + runner.task());
            System.out.println("ctx.getBean(Task.class):");
            System.out.println("  -> " + ctx.getBean(Task.class));
            System.out.println("same runner from getBean?     " + (runner == ctx.getBean(TaskRunner.class)));
        }
        System.out.println();
    }

    static void configurationModes() {
        System.out.println("== 8. Pitfall: inter-bean method calls in full vs lite mode ==");
        for (Class<?> config : new Class<?>[] {FullConfig.class, NoProxyConfig.class, LiteComponent.class}) {
            Ids.reset();
            System.out.println(config.getSimpleName() + ":");
            try (var ctx = new AnnotationConfigApplicationContext(config)) {
                var containerDs = ctx.getBean(SimpleDataSource.class);
                var repoDs = ctx.getBean(OrderRepository.class).dataSource();
                System.out.println("  config class               = " + ctx.getBean(config).getClass().getSimpleName());
                System.out.println("  SimpleDataSource instances = " + Ids.count(SimpleDataSource.class));
                System.out.println("  repository uses the bean?  " + (repoDs == containerDs)
                        + "  (" + repoDs + " vs " + containerDs + ")");
                System.out.println("  close():");
            }
        }
    }
}

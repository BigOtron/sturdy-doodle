package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.garage.Car;
import dev.shermuhammad.ioc.beans.garage.Truck;
import dev.shermuhammad.ioc.beans.order.AllRepos;
import dev.shermuhammad.ioc.beans.order.AuditService;
import dev.shermuhammad.ioc.beans.order.AutowiredFieldService;
import dev.shermuhammad.ioc.beans.order.AutowiredSetterService;
import dev.shermuhammad.ioc.beans.order.CtorService;
import dev.shermuhammad.ioc.beans.order.NamedFieldService;
import dev.shermuhammad.ioc.beans.order.OrderRepo;
import dev.shermuhammad.ioc.beans.order.QualifiedCtorService;
import dev.shermuhammad.ioc.beans.order.SetterService;
import dev.shermuhammad.ioc.config.DefaultCandidateConfig;
import dev.shermuhammad.ioc.config.NotACandidateConfig;
import dev.shermuhammad.ioc.config.ParamNameConfig;
import dev.shermuhammad.ioc.config.TwoReposConfig;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.function.Consumer;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. Explicit wiring: you name the bean, no type search ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean("refSetterService", SetterService.class,
                    bd -> bd.getPropertyValues().add("repo", new RuntimeBeanReference("jdbcRepo")));
            ctx.refresh();
            var memRepo = ctx.getBean("memRepo");
            var ctor = ctx.getBean("explicitCtorService", CtorService.class);
            var setter = ctx.getBean("explicitSetterService", SetterService.class);
            System.out.println("@Bean new CtorService(memRepo())  -> repo=" + ctor.repo()
                    + ", same as bean 'memRepo'? " + (ctor.repo() == memRepo));
            System.out.println("@Bean s.setRepo(memRepo())        -> repo=" + setter.repo()
                    + ", same as bean 'memRepo'? " + (setter.repo() == memRepo));
            System.out.println("definition property 'repo'        = "
                    + ctx.getBeanFactory().getBeanDefinition("refSetterService").getPropertyValues().get("repo"));
            System.out.println("RuntimeBeanReference setter       -> repo="
                    + ctx.getBean("refSetterService", SetterService.class).repo());
        }

        System.out.println();
        System.out.println("== 2. Autowiring: Spring searches by type, two candidates ==");
        tryRefresh(ctx -> {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean("ctorService", CtorService.class);
        });
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean("qualifiedCtorService", QualifiedCtorService.class);
            ctx.registerBean("autowiredSetterService", AutowiredSetterService.class);
            ctx.registerBean("autowiredFieldService", AutowiredFieldService.class);
            ctx.refresh();
            System.out.println("constructor @Qualifier(\"jdbcRepo\") -> repo=" + ctx.getBean(QualifiedCtorService.class).repo());
            System.out.println("@Autowired setter + @Qualifier     -> repo=" + ctx.getBean(AutowiredSetterService.class).repo());
            System.out.println("@Autowired field + @Qualifier      -> repo=" + ctx.getBean(AutowiredFieldService.class).repo());
            System.out.println("autowire mode of those definitions = "
                    + ((AbstractBeanDefinition) ctx.getBeanFactory().getBeanDefinition("autowiredSetterService")).getAutowireMode()
                    + " (AUTOWIRE_NO)");
        }

        System.out.println();
        System.out.println("== 3. Twist: a @Bean method parameter is autowired ==");
        System.out.println("parameter names Spring can see on svc(..) = "
                + Arrays.toString(new DefaultParameterNameDiscoverer().getParameterNames(svcMethod())));
        tryRefresh(ctx -> ctx.register(ParamNameConfig.class),
                ctx -> System.out.println("svc(OrderRepo jdbcRepo) -> repo=" + ctx.getBean(CtorService.class).repo()));

        System.out.println();
        System.out.println("== 4. Autowire mode NO (the default) on a plain JavaBean ==");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_NO, bf -> {});

        System.out.println();
        System.out.println("== 5. Autowire mode BY_NAME ==");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_NAME, bf -> {});

        System.out.println();
        System.out.println("== 6. Autowire mode BY_TYPE ==");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_TYPE, bf -> {});

        System.out.println();
        System.out.println("== 7. BY_TYPE with two Engine beans ==");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_TYPE, Garage::addTurboEngine);

        System.out.println();
        System.out.println("== 8. BY_TYPE with two engines, but 'engine' set explicitly ==");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_TYPE, bf -> {
            Garage.addTurboEngine(bf);
            bf.getBeanDefinition("car").getPropertyValues().add("engine", new RuntimeBeanReference("turboEngine"));
        });

        System.out.println();
        System.out.println("== 9. Bean 'engine' with autowireCandidate=false ==");
        System.out.println("-- BY_TYPE:");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_TYPE, bf -> bf.getBeanDefinition("engine").setAutowireCandidate(false));
        System.out.println("-- BY_NAME:");
        showCar(AutowireCapableBeanFactory.AUTOWIRE_BY_NAME, bf -> bf.getBeanDefinition("engine").setAutowireCandidate(false));

        System.out.println();
        System.out.println("== 10. Autowire mode CONSTRUCTOR ==");
        showTruck("one engine ", 1);
        showTruck("no engine  ", 0);
        showTruck("two engines", 2);

        System.out.println();
        System.out.println("== 11. @Bean(autowireCandidate = false) ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(NotACandidateConfig.class);
            ctx.registerBean("ctorService", CtorService.class);
            ctx.registerBean("allRepos", AllRepos.class);
            ctx.refresh();
            System.out.println("CtorService(OrderRepo)        -> " + ctx.getBean(CtorService.class).repo());
            System.out.println("AllRepos(List<OrderRepo>)     -> " + ctx.getBean(AllRepos.class).repos());
            System.out.println("getBean(\"auditRepo\")          -> " + ctx.getBean("auditRepo"));
            System.out.println("getBean(OrderRepo.class)      -> " + ctx.getBean(OrderRepo.class));
            System.out.println("getBeansOfType(OrderRepo)     -> " + ctx.getBeansOfType(OrderRepo.class).keySet());
            System.out.println("getBeanProvider(..).stream()  -> " + ctx.getBeanProvider(OrderRepo.class).stream().toList());
        }
        System.out.println("-- @Autowired OrderRepo auditRepo (field name = bean name):");
        tryRefresh(ctx -> {
            ctx.register(NotACandidateConfig.class);
            ctx.registerBean("namedFieldService", NamedFieldService.class);
        }, ctx -> System.out.println("field auditRepo -> " + ctx.getBean(NamedFieldService.class).repo()));

        System.out.println();
        System.out.println("== 12. @Bean(defaultCandidate = false) + @Qualifier(\"audit\") ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(DefaultCandidateConfig.class);
            ctx.registerBean("ctorService", CtorService.class);
            ctx.registerBean("auditService", AuditService.class);
            ctx.registerBean("allRepos", AllRepos.class);
            ctx.refresh();
            System.out.println("CtorService(OrderRepo)                -> " + ctx.getBean(CtorService.class).repo());
            System.out.println("AuditService(@Qualifier(\"audit\") ..)  -> " + ctx.getBean(AuditService.class).repo());
            System.out.println("AllRepos(List<OrderRepo>)             -> " + ctx.getBean(AllRepos.class).repos());
        }
        System.out.println("-- the non-default bean is the only OrderRepo:");
        tryRefresh(ctx -> {
            ctx.registerBean("auditRepo", OrderRepo.class, () -> new OrderRepo("audit"),
                    bd -> ((AbstractBeanDefinition) bd).setDefaultCandidate(false));
            ctx.registerBean("ctorService", CtorService.class);
        }, ctx -> System.out.println("CtorService(OrderRepo) -> " + ctx.getBean(CtorService.class).repo()));
    }

    private static void showCar(int autowireMode, Consumer<DefaultListableBeanFactory> tweak) {
        var bf = Garage.withCar(autowireMode);
        tweak.accept(bf);
        try {
            System.out.println(bf.getBean("car", Car.class));
        } catch (RuntimeException ex) {
            System.out.println("FAILED: " + ex.getClass().getSimpleName());
            System.out.println("  message: " + ex.getMessage());
        }
    }

    private static void showTruck(String label, int engines) {
        var bf = Garage.withTruck(engines);
        try {
            System.out.println(label + " -> truck.engine=" + bf.getBean(Truck.class).getEngine());
        } catch (RuntimeException ex) {
            System.out.println(label + " -> FAILED: " + ex.getClass().getSimpleName());
            System.out.println("  message: " + ex.getMessage());
        }
    }

    private static Method svcMethod() {
        try {
            return ParamNameConfig.class.getMethod("svc", OrderRepo.class);
        } catch (NoSuchMethodException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void tryRefresh(Consumer<AnnotationConfigApplicationContext> setup) {
        tryRefresh(setup, ctx -> System.out.println("refresh() OK"));
    }

    private static void tryRefresh(Consumer<AnnotationConfigApplicationContext> setup,
                                   Consumer<AnnotationConfigApplicationContext> onSuccess) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            setup.accept(ctx);
            ctx.refresh();
            onSuccess.accept(ctx);
        } catch (RuntimeException ex) {
            System.out.println("refresh() FAILED: " + ex.getClass().getSimpleName());
            System.out.println("  message: " + ex.getMessage());
        }
    }
}

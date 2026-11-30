package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.AuditClock;
import dev.shermuhammad.ioc.beans.AuditLog;
import dev.shermuhammad.ioc.beans.GreetingService;
import dev.shermuhammad.ioc.beans.Ids;
import dev.shermuhammad.ioc.beans.OrderRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingletonScopeTest {

    @BeforeEach
    void reset() {
        Ids.reset();
    }

    // ---- 1. per bean definition -------------------------------------------------------------

    @Test
    void twoBeanMethodsOfTheSameClassAreTwoSingletons() {
        try (var ctx = new AnnotationConfigApplicationContext(TwoDataSourcesConfig.class)) {
            var orders = ctx.getBean("ordersDataSource");
            assertSame(orders, ctx.getBean("ordersDataSource"));
            assertNotSame(orders, ctx.getBean("reportsDataSource"));
            assertEquals(2, ctx.getBeansOfType(SimpleDataSource.class).size());
        }
    }

    @Test
    void getBeanByTypeWithTwoCandidatesFails() {
        try (var ctx = new AnnotationConfigApplicationContext(TwoDataSourcesConfig.class)) {
            var ex = assertThrowsExactly(NoUniqueBeanDefinitionException.class,
                    () -> ctx.getBean(SimpleDataSource.class));
            assertEquals(2, ex.getNumberOfBeansFound());
        }
    }

    @Configuration
    static class PrimaryDataSourceConfig {
        @Bean
        @Primary
        SimpleDataSource ordersDataSource() {
            return new SimpleDataSource("orders");
        }

        @Bean
        SimpleDataSource reportsDataSource() {
            return new SimpleDataSource("reports");
        }
    }

    @Test
    void primaryMakesGetBeanByTypeWorkButBothSingletonsStillExist() {
        try (var ctx = new AnnotationConfigApplicationContext(PrimaryDataSourceConfig.class)) {
            assertSame(ctx.getBean("ordersDataSource"), ctx.getBean(SimpleDataSource.class));
            assertEquals(2, Ids.count(SimpleDataSource.class));
        }
    }

    @Test
    void anAliasIsTheSameSingletonNotANewOne() {
        try (var ctx = new AnnotationConfigApplicationContext(TwoDataSourcesConfig.class)) {
            ctx.registerAlias("ordersDataSource", "mainDataSource");
            assertSame(ctx.getBean("ordersDataSource"), ctx.getBean("mainDataSource"));
        }
    }

    // ---- 2. per container -------------------------------------------------------------------

    @Test
    void twoContextsHaveTwoInstances() {
        try (var first = new AnnotationConfigApplicationContext(PerContainerConfig.class);
             var second = new AnnotationConfigApplicationContext(PerContainerConfig.class)) {
            assertNotSame(first.getBean(SimpleDataSource.class), second.getBean(SimpleDataSource.class));
        }
    }

    @Test
    void aChildContextSeesTheParentSingletonInsteadOfCreatingItsOwn() {
        try (var parent = new AnnotationConfigApplicationContext(PerContainerConfig.class);
             var child = new AnnotationConfigApplicationContext()) {
            child.setParent(parent);
            child.refresh();
            assertSame(parent.getBean(SimpleDataSource.class), child.getBean(SimpleDataSource.class));
            assertEquals(1, Ids.count(SimpleDataSource.class));
        }
    }

    // ---- 3. registry internals --------------------------------------------------------------

    @Test
    void singletonLockIsAReentrantLock() throws Exception {
        assertInstanceOf(ReentrantLock.class, App.lockOf(new DefaultListableBeanFactory()));
    }

    @Test
    void lazySingletonIsCreatedOnFirstRequestOnly() {
        try (var ctx = new AnnotationConfigApplicationContext(LifecycleConfig.class)) {
            assertTrue(ctx.getBeanFactory().containsSingleton("orderService"));
            assertFalse(ctx.getBeanFactory().containsSingleton("reportGenerator"));
            assertEquals(0, Ids.count(ReportGenerator.class));
            assertSame(ctx.getBean(ReportGenerator.class), ctx.getBean(ReportGenerator.class));
            assertEquals(1, Ids.count(ReportGenerator.class));
        }
    }

    @Configuration
    static class EagerUserOfLazyBeanConfig {
        @Bean
        @Lazy
        ReportGenerator reportGenerator() {
            return new ReportGenerator();
        }

        @Bean
        String reportHolder(ReportGenerator reportGenerator) {
            return "holds " + reportGenerator;
        }
    }

    @Test
    void lazyIsIgnoredWhenAnEagerBeanInjectsIt() {
        try (var ctx = new AnnotationConfigApplicationContext(EagerUserOfLazyBeanConfig.class)) {
            assertTrue(ctx.getBeanFactory().containsSingleton("reportGenerator"));
            assertEquals(1, Ids.count(ReportGenerator.class));
        }
    }

    // ---- 4. destruction ---------------------------------------------------------------------

    @Test
    void dependentBeanMapIsFilledFromInjectionAndEmptiedOnClose() {
        var ctx = new AnnotationConfigApplicationContext(LifecycleConfig.class);
        var bf = ctx.getDefaultListableBeanFactory();
        assertArrayEquals(new String[] {"orderRepository"}, bf.getDependentBeans("dataSource"));
        // a @Bean method's result also depends on its @Configuration bean, the "factory bean"
        assertEquals(List.of("dataSource", "lifecycleConfig"),
                List.of(bf.getDependenciesForBean("orderRepository")).stream().sorted().toList());
        ctx.close();
        assertEquals(0, bf.getSingletonCount());
    }

    @Test
    void destroyingADependencyDestroysItsDependentsFirst() {
        try (var ctx = new AnnotationConfigApplicationContext(LifecycleConfig.class)) {
            var bf = ctx.getDefaultListableBeanFactory();
            bf.destroySingleton("dataSource");
            assertFalse(bf.containsSingleton("orderRepository"));
            assertFalse(bf.containsSingleton("orderService"));
            assertTrue(bf.containsSingleton("lifecycleConfig"));
        }
    }

    @Test
    void afterCloseTheContextRefusesGetBean() {
        var ctx = new AnnotationConfigApplicationContext(LifecycleConfig.class);
        ctx.close();
        var ex = assertThrowsExactly(IllegalStateException.class, () -> ctx.getBean(OrderRepository.class));
        assertTrue(ex.getMessage().endsWith("has been closed already"));
    }

    @Test
    void innerMethodCallInFullModeIsAlsoRecordedAsADependency() {
        try (var ctx = new AnnotationConfigApplicationContext(FullConfig.class)) {
            assertArrayEquals(new String[] {"orderRepository"},
                    ctx.getDefaultListableBeanFactory().getDependentBeans("dataSource"));
        }
    }

    // ---- 5. registerSingleton ---------------------------------------------------------------

    @Test
    void registerSingletonSkipsPostConstructAndPreDestroy() {
        var clock = new AuditClock();
        var ctx = new AnnotationConfigApplicationContext();
        ctx.getBeanFactory().registerSingleton("auditClock", clock);
        ctx.registerBean(AuditLog.class);
        ctx.refresh();
        assertSame(clock, ctx.getBean(AuditLog.class).clock());
        assertFalse(clock.initialized());
        assertThrowsExactly(NoSuchBeanDefinitionException.class,
                () -> ctx.getBeanFactory().getBeanDefinition("auditClock"));
        ctx.close();
        assertFalse(clock.destroyed());
    }

    @Test
    void registerSingletonAfterRefreshIsStillNotInitialized() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.refresh();
            var clock = new AuditClock();
            ctx.getBeanFactory().registerSingleton("auditClock", clock);
            assertSame(clock, ctx.getBean(AuditClock.class));
            assertFalse(clock.initialized(), "the post-processors exist now, but nothing calls them");
        }
    }

    @Test
    void registerSingletonIsNotPassedThroughBeanPostProcessors() {
        List<String> seen = new ArrayList<>();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    seen.add(beanName);
                    return bean;
                }
            });
            ctx.getBeanFactory().registerSingleton("manualClock", new AuditClock());
            ctx.registerBean("managedClock", AuditClock.class, AuditClock::new);
            ctx.refresh();
        }
        assertTrue(seen.contains("managedClock"));
        assertFalse(seen.contains("manualClock"));
    }

    @Test
    void registerSingletonWithAnExistingNameFails() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.refresh();
            ctx.getBeanFactory().registerSingleton("auditClock", new AuditClock());
            assertThrowsExactly(IllegalStateException.class,
                    () -> ctx.getBeanFactory().registerSingleton("auditClock", new AuditClock()));
        }
    }

    @Test
    void registerBeanGoesThroughTheFullLifecycle() {
        AuditClock clock;
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("auditClock", AuditClock.class, AuditClock::new);
            ctx.refresh();
            clock = ctx.getBean(AuditClock.class);
            assertTrue(clock.initialized());
        }
        assertTrue(clock.destroyed());
    }

    // ---- 6-8. pitfalls ----------------------------------------------------------------------

    @Test
    void mutableFieldLeaksBetweenThreads() throws Exception {
        var service = new GreetingService();
        assertArrayEquals(new String[] {"alice got \"Hello, bob\"", "bob got \"Hello, bob\""},
                App.interleave(service, false));
        assertArrayEquals(new String[] {"alice got \"Hello, alice\"", "bob got \"Hello, bob\""},
                App.interleave(service, true));
    }

    @Test
    void aSingletonKeepsTheOnePrototypeItWasGiven() {
        try (var ctx = new AnnotationConfigApplicationContext(TaskConfig.class)) {
            var runner = ctx.getBean(TaskRunner.class);
            assertSame(runner.task(), ctx.getBean(TaskRunner.class).task());
            assertNotSame(runner.task(), ctx.getBean(Task.class));
        }
    }

    @Test
    void fullModeReturnsTheContainerSingleton() {
        try (var ctx = new AnnotationConfigApplicationContext(FullConfig.class)) {
            assertSame(ctx.getBean(SimpleDataSource.class), ctx.getBean(OrderRepository.class).dataSource());
            assertEquals(1, Ids.count(SimpleDataSource.class));
        }
    }

    @Test
    void noProxyModeCreatesAStrayUnmanagedInstance() {
        try (var ctx = new AnnotationConfigApplicationContext(NoProxyConfig.class)) {
            assertNotSame(ctx.getBean(SimpleDataSource.class), ctx.getBean(OrderRepository.class).dataSource());
            assertEquals(2, Ids.count(SimpleDataSource.class));
            assertEquals(NoProxyConfig.class, ctx.getBean(NoProxyConfig.class).getClass());
        }
    }

    @Test
    void liteComponentBehavesLikeNoProxyMode() {
        try (var ctx = new AnnotationConfigApplicationContext(LiteComponent.class)) {
            assertNotSame(ctx.getBean(SimpleDataSource.class), ctx.getBean(OrderRepository.class).dataSource());
            assertEquals(2, Ids.count(SimpleDataSource.class));
        }
    }
}

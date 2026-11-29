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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;

import static org.junit.jupiter.api.Assertions.*;

class EagerVsLazyInitializationTest {

    @BeforeEach
    void clearLog() {
        Log.clear();
    }

    @Test
    void bareFactoryCreatesASingletonOnlyOnFirstGetBean() {
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("engine", new RootBeanDefinition(Engine.class));
        assertEquals(List.of(), Log.events());
        bf.getBean("engine");
        assertEquals(List.of("Engine() created"), Log.events());
    }

    @Test
    void preInstantiateSingletonsIsWhatMakesItEager() {
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("engine", new RootBeanDefinition(Engine.class));
        bf.preInstantiateSingletons();
        assertEquals(List.of("Engine() created"), Log.events());
        assertTrue(bf.containsSingleton("engine"));
    }

    @Test
    void contextCreatesSingletonsDuringRefreshDependencyFirst() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("car", Car.class);
            ctx.registerBean("engine", Engine.class);
            ctx.refresh();
            assertEquals(List.of("Engine() created", "Car(Engine) created"), Log.events());
            ctx.getBean(Car.class);
            assertEquals(2, Log.events().size());   // nothing new
        }
    }

    @Test
    void eagerBeanWithMissingPropertyFailsRefresh() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("reportClient", ReportClient.class);
        var e = assertThrowsExactly(BeanCreationException.class, ctx::refresh);
        var root = NestedExceptionUtils.getMostSpecificCause(e);
        assertInstanceOf(IllegalStateException.class, root);
        assertEquals("report.url is not set", root.getMessage());
    }

    @Test
    void lazyBeanWithMissingPropertyFailsOnFirstGetBean() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportClient", ReportClient.class, bd -> bd.setLazyInit(true));
            assertDoesNotThrow(ctx::refresh);
            assertEquals(List.of(), Log.events());
            var e = assertThrowsExactly(BeanCreationException.class, () -> ctx.getBean("reportClient"));
            assertInstanceOf(IllegalStateException.class, NestedExceptionUtils.getMostSpecificCause(e));
        }
    }

    @Test
    void eagerBeanWithMissingReferenceFailsRefresh() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("invoiceService", InvoiceService.class);
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NoSuchBeanDefinitionException.class, NestedExceptionUtils.getMostSpecificCause(e));
    }

    @Test
    void missingReferenceIsOnlyFoundWhenTheDependentIsCreated() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("invoiceService", InvoiceService.class, bd -> bd.setLazyInit(true));
            assertDoesNotThrow(ctx::refresh);        // the definition names a type nobody provides; nobody checks yet
            var e = assertThrowsExactly(UnsatisfiedDependencyException.class, () -> ctx.getBean("invoiceService"));
            assertInstanceOf(NoSuchBeanDefinitionException.class, NestedExceptionUtils.getMostSpecificCause(e));
        }
    }

    @Test
    void lazyByDefaultCreatesOnlyExplicitlyEagerBeansDuringRefresh() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.addBeanFactoryPostProcessor(new LazyByDefault());
            ctx.registerBean("car", Car.class);
            ctx.registerBean("engine", Engine.class);
            ctx.registerBean("startupCheck", StartupCheck.class);
            ctx.refresh();
            assertEquals(List.of("StartupCheck() created (marked @Lazy(false))"), Log.events());
            assertTrue(ctx.getBeanDefinition("car").isLazyInit());
            assertFalse(ctx.getBeanDefinition("startupCheck").isLazyInit());
        }
    }

    @Test
    void lazyBeanNeededByAnEagerBeanIsCreatedAtStartupAnyway() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("warmup", Warmup.class);
            ctx.registerBean("lazyCache", LazyCache.class);
            ctx.refresh();
            assertTrue(ctx.getBeanDefinition("lazyCache").isLazyInit());
            assertEquals(List.of("LazyCache() created (marked @Lazy)", "Warmup(LazyCache) created"), Log.events());
        }
    }

    @Test
    void lazyInjectionPointDefersCreationUntilFirstMethodCall() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("searchPage", SearchPage.class);
            ctx.registerBean("heavyIndex", HeavyIndex.class);
            ctx.refresh();
            var page = ctx.getBean(SearchPage.class);
            assertTrue(AopUtils.isAopProxy(page.getIndex()));
            assertFalse(ctx.getBeanFactory().containsSingleton("heavyIndex"));
            assertEquals(42, page.getIndex().size());
            assertTrue(ctx.getBeanFactory().containsSingleton("heavyIndex"));
            assertNotSame(ctx.getBean(HeavyIndex.class), page.getIndex());   // the field still holds the proxy
        }
    }

    @Test
    void prototypeIsNeverPreInstantiated() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("engine", Engine.class, bd -> bd.setScope(BeanDefinition.SCOPE_PROTOTYPE));
            ctx.refresh();
            assertEquals(List.of(), Log.events());
            ctx.getBean(Engine.class);
            ctx.getBean(Engine.class);
            assertEquals(2, Log.events().size());
        }
    }

    @Test
    void collaboratorIsFullyConfiguredBeforeItIsInjected() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("shop", Shop.class);
            ctx.registerBean("warehouse", Warehouse.class, bd -> bd.setInitMethodName("open"));
            ctx.refresh();
            var shop = ctx.getBean(Shop.class);
            assertTrue(shop.warehouseWasOpenWhenInjected());
            assertEquals("central", shop.getWarehouse().getName());
            assertEquals(List.of(
                    "Shop() constructed",
                    "Warehouse() constructed",
                    "Warehouse.setName(central)",
                    "Warehouse.afterPropertiesSet()",
                    "Warehouse.open()               (init method)",
                    "Shop.setWarehouse(..) injected, warehouse.isOpen() = true"), Log.events());
        }
    }
}

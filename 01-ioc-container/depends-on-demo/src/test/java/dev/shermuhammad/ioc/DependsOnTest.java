package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.cycle.Chicken;
import dev.shermuhammad.ioc.beans.cycle.Egg;
import dev.shermuhammad.ioc.beans.db.Database;
import dev.shermuhammad.ioc.beans.db.SchemaMigrator;
import dev.shermuhammad.ioc.beans.order.EarlyBird;
import dev.shermuhammad.ioc.beans.order.Worm;
import dev.shermuhammad.ioc.beans.report.MigratedReportService;
import dev.shermuhammad.ioc.beans.report.ReportService;
import dev.shermuhammad.ioc.config.ReportConfig;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.*;

class DependsOnTest {

    @BeforeEach
    void reset() {
        Log.clear();
        Database.reset();
    }

    @Test
    void withoutDependsOnCreationFollowsRegistrationOrder() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportService", ReportService.class);
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
            ctx.refresh();
            assertEquals(List.of(), ctx.getBean(ReportService.class).tablesSeen());
        }
    }

    @Test
    void dependsOnOnTheClassCreatesTheDependencyFirst() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportService", MigratedReportService.class);
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
            ctx.refresh();
            assertEquals(List.of("orders"), ctx.getBean(ReportService.class).tablesSeen());
            assertTrue(Log.events().get(0).startsWith("SchemaMigrator()"));
        }
    }

    @Test
    void theAnnotationEndsUpAsDefinitionMetadataAndAsARecordedDependency() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportService", MigratedReportService.class);
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
            ctx.refresh();
            var bf = ctx.getBeanFactory();
            assertArrayEquals(new String[] {"schemaMigrator"}, bf.getBeanDefinition("reportService").getDependsOn());
            assertArrayEquals(new String[] {"reportService"}, bf.getDependentBeans("schemaMigrator"));
            assertArrayEquals(new String[] {"schemaMigrator"}, bf.getDependenciesForBean("reportService"));
        }
    }

    @Test
    void severalNamesAreInitializedInTheOrderTheyAreListed() {
        try (var ctx = new AnnotationConfigApplicationContext(ReportConfig.class)) {
            assertEquals(List.of(
                    "SchemaMigrator() created, table 'orders' created",
                    "SeedData() created, inserted 3 rows",
                    "ReportService() created, sees tables=[orders], rows=3"), Log.events());
        }
    }

    @Test
    void closeDestroysDependentsBeforeTheirDependencies() {
        var ctx = new AnnotationConfigApplicationContext(ReportConfig.class);
        Log.clear();
        ctx.close();
        assertEquals(List.of("ReportService destroyed", "SeedData destroyed", "SchemaMigrator destroyed"),
                Log.events());
    }

    @Test
    void destroyingOneSingletonTakesItsDependentsDownWithIt() {
        try (var ctx = new AnnotationConfigApplicationContext(ReportConfig.class)) {
            Log.clear();
            ctx.getDefaultListableBeanFactory().destroySingleton("schemaMigrator");
            assertEquals(List.of("ReportService destroyed", "SchemaMigrator destroyed"), Log.events());
            assertFalse(ctx.getBeanFactory().containsSingleton("reportService"));
            assertTrue(ctx.getBeanFactory().containsSingleton("seedData"));
        }
    }

    @Test
    void aBareBeanFactoryIgnoresTheAnnotation() {
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("reportService", new RootBeanDefinition(MigratedReportService.class));
        bf.registerBeanDefinition("schemaMigrator", new RootBeanDefinition(SchemaMigrator.class));
        assertNull(bf.getBeanDefinition("reportService").getDependsOn());
        bf.preInstantiateSingletons();
        assertEquals(List.of(), bf.getBean(ReportService.class).tablesSeen());
    }

    @Test
    void dependsOnIsADefinitionPropertySoSettingItWorksWithoutAnnotations() {
        var bf = new DefaultListableBeanFactory();
        var def = new RootBeanDefinition(ReportService.class);
        def.setDependsOn("schemaMigrator");
        bf.registerBeanDefinition("reportService", def);
        bf.registerBeanDefinition("schemaMigrator", new RootBeanDefinition(SchemaMigrator.class));
        bf.preInstantiateSingletons();
        assertEquals(List.of("orders"), bf.getBean(ReportService.class).tablesSeen());
    }

    @Test
    void aDependsOnCycleFailsTheStartup() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("chicken", Chicken.class);
        ctx.registerBean("egg", Egg.class);
        var ex = assertThrowsExactly(BeanCreationException.class, ctx::refresh);
        assertEquals("egg", ex.getBeanName());
        assertTrue(ex.getMessage().endsWith("Circular depends-on relationship between 'egg' and 'chicken'"),
                ex.getMessage());
    }

    @Test
    void aMissingNameFailsWithTheNoSuchBeanDefinitionExceptionAsCause() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("reportService", ReportService.class, bd -> bd.setDependsOn("schemaMigrater"));
        ctx.registerBean("schemaMigrator", SchemaMigrator.class);
        var ex = assertThrowsExactly(BeanCreationException.class, ctx::refresh);
        assertTrue(ex.getMessage().endsWith("'reportService' depends on missing bean 'schemaMigrater'"),
                ex.getMessage());
        assertInstanceOf(NoSuchBeanDefinitionException.class, ex.getCause());
    }

    @Test
    void orderDoesNotChangeCreationOrder() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("worm", Worm.class);
            ctx.registerBean("earlyBird", EarlyBird.class);
            ctx.refresh();
            assertEquals(List.of("Worm() created", "EarlyBird() created"), Log.events());
        }
    }

    @Test
    void anEagerBeanThatDependsOnALazyBeanCreatesItAtStartup() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("schemaMigrator", SchemaMigrator.class, bd -> bd.setLazyInit(true));
            ctx.registerBean("reportService", MigratedReportService.class);
            ctx.refresh();
            assertTrue(ctx.getBeanFactory().getBeanDefinition("schemaMigrator").isLazyInit());
            assertTrue(ctx.getBeanFactory().containsSingleton("schemaMigrator"));
        }
    }

    @Test
    void aLazyDependentStillGetsItsDependencyFirstOnFirstUse() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("schemaMigrator", SchemaMigrator.class, bd -> bd.setLazyInit(true));
            ctx.registerBean("reportService", MigratedReportService.class, bd -> bd.setLazyInit(true));
            ctx.refresh();
            assertEquals(List.of(), Log.events());
            ctx.getBean(ReportService.class);
            assertEquals(List.of(
                    "SchemaMigrator() created, table 'orders' created",
                    "MigratedReportService() created, sees tables=[orders], rows=0"), Log.events());
        }
    }
}

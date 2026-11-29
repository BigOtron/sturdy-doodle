package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.cycle.Chicken;
import dev.shermuhammad.ioc.beans.cycle.Egg;
import dev.shermuhammad.ioc.beans.db.Database;
import dev.shermuhammad.ioc.beans.db.SchemaMigrator;
import dev.shermuhammad.ioc.beans.report.MigratedReportService;
import dev.shermuhammad.ioc.beans.report.ReportService;
import dev.shermuhammad.ioc.config.ReportConfig;
import java.util.Arrays;
import java.util.function.Consumer;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. No depends-on: creation follows registration order ==");
        Database.reset();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportService", ReportService.class);
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
            ctx.refresh();
            System.out.println("-- close():");
        }

        System.out.println();
        System.out.println("== 2. @DependsOn on the class ==");
        Database.reset();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("reportService", MigratedReportService.class); // still registered first
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
            ctx.refresh();
            var bf = ctx.getBeanFactory();
            System.out.println("definition dependsOn(reportService)  = "
                    + Arrays.toString(bf.getBeanDefinition("reportService").getDependsOn()));
            System.out.println("getDependentBeans(schemaMigrator)    = "
                    + Arrays.toString(bf.getDependentBeans("schemaMigrator")));
            System.out.println("getDependenciesForBean(reportService) = "
                    + Arrays.toString(bf.getDependenciesForBean("reportService")));
            System.out.println("-- close():");
        }

        System.out.println();
        System.out.println("== 3. @DependsOn on a @Bean method, two names ==");
        Database.reset();
        try (var ctx = new AnnotationConfigApplicationContext(ReportConfig.class)) {
            System.out.println("getDependenciesForBean(reportService) = "
                    + Arrays.toString(ctx.getBeanFactory().getDependenciesForBean("reportService")));
            System.out.println("-- close(): dependents go first");
        }

        System.out.println();
        System.out.println("== 4. Destroying one bean destroys its dependents first ==");
        Database.reset();
        try (var ctx = new AnnotationConfigApplicationContext(ReportConfig.class)) {
            System.out.println("-- destroySingleton(\"schemaMigrator\"):");
            ctx.getDefaultListableBeanFactory().destroySingleton("schemaMigrator");
            System.out.println("containsSingleton(reportService) = "
                    + ctx.getBeanFactory().containsSingleton("reportService"));
            System.out.println("containsSingleton(seedData)      = "
                    + ctx.getBeanFactory().containsSingleton("seedData"));
            System.out.println("-- close():");
        }

        System.out.println();
        System.out.println("== 5. Trap: a bare bean factory ignores @DependsOn ==");
        Database.reset();
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("reportService", new RootBeanDefinition(MigratedReportService.class));
        bf.registerBeanDefinition("schemaMigrator", new RootBeanDefinition(SchemaMigrator.class));
        System.out.println("definition dependsOn(reportService) = "
                + Arrays.toString(bf.getBeanDefinition("reportService").getDependsOn()));
        bf.preInstantiateSingletons();
        System.out.println("-- same factory setup, but setDependsOn(..) on the definition:");
        Database.reset();
        var bf2 = new DefaultListableBeanFactory();
        var reportDef = new RootBeanDefinition(ReportService.class);
        reportDef.setDependsOn("schemaMigrator");
        bf2.registerBeanDefinition("reportService", reportDef);
        bf2.registerBeanDefinition("schemaMigrator", new RootBeanDefinition(SchemaMigrator.class));
        bf2.preInstantiateSingletons();

        System.out.println();
        System.out.println("== 6. Circular @DependsOn fails at startup ==");
        tryRefresh(ctx -> {
            ctx.registerBean("chicken", Chicken.class);
            ctx.registerBean("egg", Egg.class);
        });

        System.out.println();
        System.out.println("== 7. @DependsOn naming a bean that does not exist ==");
        Database.reset();
        tryRefresh(ctx -> {
            ctx.registerBean("reportService", ReportService.class, bd -> bd.setDependsOn("schemaMigrater"));
            ctx.registerBean("schemaMigrator", SchemaMigrator.class);
        });
    }

    private static void tryRefresh(Consumer<AnnotationConfigApplicationContext> setup) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            setup.accept(ctx);
            ctx.refresh();
            System.out.println("refresh() OK");
        } catch (RuntimeException ex) {
            System.out.println("refresh() FAILED: " + ex.getClass().getSimpleName());
            System.out.println("  message: " + ex.getMessage());
        }
    }
}

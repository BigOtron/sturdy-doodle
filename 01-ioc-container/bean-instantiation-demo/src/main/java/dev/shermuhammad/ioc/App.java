package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.MarkedWins;
import dev.shermuhammad.ioc.beans.NoArgWins;
import dev.shermuhammad.ioc.beans.OneConstructor;
import dev.shermuhammad.ioc.beans.PrivateConstructor;
import dev.shermuhammad.ioc.beans.Clock;
import dev.shermuhammad.ioc.beans.Repo;
import dev.shermuhammad.ioc.config.ClockConfig;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. Constructors and @Bean methods ==");
        try (var ctx = new AnnotationConfigApplicationContext(
                Repo.class, OneConstructor.class, NoArgWins.class, MarkedWins.class,
                PrivateConstructor.class, ClockConfig.class)) {
            System.out.println("context started");
            System.out.println("OneConstructor got repo? " + (ctx.getBean(OneConstructor.class).getRepo() != null));
            System.out.println("NoArgWins got repo?      " + (ctx.getBean(NoArgWins.class).getRepo() != null));
            System.out.println("MarkedWins got repo?     " + (ctx.getBean(MarkedWins.class).getRepo() != null));
            System.out.println("clock zone               = " + ctx.getBean(Clock.class).getZone());
        }

        System.out.println();
        System.out.println("== 2. Nested class names as Strings ==");
        String pkg = "dev.shermuhammad.ioc.beans.";
        for (String className : new String[] {
                pkg + "Outer$Mid", pkg + "Outer.Mid",
                pkg + "Outer$Mid$Deep", pkg + "Outer$Mid.Deep", pkg + "Outer.Mid.Deep"}) {
            System.out.printf("%-45s -> %s%n", className, tryToCreate(className));
        }
    }

    // Registers a bean by class NAME (a String), the way a class name in config or a
    // scanned resource reaches the container, then asks for it.
    private static String tryToCreate(String className) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBeanDefinition("nested",
                    BeanDefinitionBuilder.genericBeanDefinition(className).getBeanDefinition());
            ctx.refresh();
            return "created " + ctx.getBean("nested").getClass().getSimpleName();
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }
}

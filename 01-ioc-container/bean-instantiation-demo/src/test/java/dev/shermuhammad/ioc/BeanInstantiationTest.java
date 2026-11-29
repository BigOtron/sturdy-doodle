package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.MarkedWins;
import dev.shermuhammad.ioc.beans.NoArgWins;
import dev.shermuhammad.ioc.beans.NoChoice;
import dev.shermuhammad.ioc.beans.OneConstructor;
import dev.shermuhammad.ioc.beans.Outer;
import dev.shermuhammad.ioc.beans.PrivateConstructor;
import dev.shermuhammad.ioc.beans.Repo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanInstantiationException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.CannotLoadBeanClassException;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.*;

class BeanInstantiationTest {

    @Test
    void singleConstructorIsUsedWithoutAutowired() {
        try (var ctx = new AnnotationConfigApplicationContext(Repo.class, OneConstructor.class)) {
            assertSame(ctx.getBean(Repo.class), ctx.getBean(OneConstructor.class).getRepo());
        }
    }

    @Test
    void noArgConstructorWinsWhenNothingIsMarked() {
        try (var ctx = new AnnotationConfigApplicationContext(Repo.class, NoArgWins.class)) {
            assertNull(ctx.getBean(NoArgWins.class).getRepo());
        }
    }

    @Test
    void autowiredConstructorWins() {
        try (var ctx = new AnnotationConfigApplicationContext(Repo.class, MarkedWins.class)) {
            assertNotNull(ctx.getBean(MarkedWins.class).getRepo());
        }
    }

    @Test
    void privateConstructorIsFine() {
        try (var ctx = new AnnotationConfigApplicationContext(PrivateConstructor.class)) {
            assertNotNull(ctx.getBean(PrivateConstructor.class));
        }
    }

    @Test
    void twoConstructorsWithoutNoArgOneFail() {
        var e = assertThrowsExactly(BeanCreationException.class, () ->
                new AnnotationConfigApplicationContext(Repo.class, OneConstructor.class, NoChoice.class));
        var cause = assertInstanceOf(BeanInstantiationException.class, e.getCause());
        assertTrue(cause.getMessage().contains("No default constructor found"), cause.getMessage());
        System.out.println("NoChoice -> " + e.getMessage());
    }

    @Test
    void nestedClassNameWithDollarWorks() {
        assertEquals(Outer.Mid.Deep.class, create("dev.shermuhammad.ioc.beans.Outer$Mid$Deep").getClass());
    }

    @Test
    void dotsWorkForOneNestingLevelOnly() {
        assertEquals(Outer.Mid.class, create("dev.shermuhammad.ioc.beans.Outer.Mid").getClass());
        assertEquals(Outer.Mid.Deep.class, create("dev.shermuhammad.ioc.beans.Outer$Mid.Deep").getClass());
        assertThrowsExactly(CannotLoadBeanClassException.class,
                () -> create("dev.shermuhammad.ioc.beans.Outer.Mid.Deep"));
    }

    private static Object create(String className) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBeanDefinition("nested",
                    BeanDefinitionBuilder.genericBeanDefinition(className).getBeanDefinition());
            ctx.refresh();
            return ctx.getBean("nested");
        }
    }
}

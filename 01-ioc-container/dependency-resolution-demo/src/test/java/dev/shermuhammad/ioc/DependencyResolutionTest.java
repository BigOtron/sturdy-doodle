package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.OrderRepo;
import dev.shermuhammad.ioc.beans.OrderService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.ConversionNotSupportedException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.BeanCurrentlyInCreationException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.convert.support.DefaultConversionService;

import static org.junit.jupiter.api.Assertions.*;

class DependencyResolutionTest {

    // --- tiny beans used only here ---
    public static class NeedsInt {
        final int n;
        public NeedsInt(@Value("${orders.region}") int n) { this.n = n; }
    }

    public static class NeedsDuration {
        final Duration timeout;
        public NeedsDuration(@Value("PT10S") Duration timeout) { this.timeout = timeout; }
    }

    public static class A { public A(B b) { } }
    public static class B { public B(A a) { } }

    // --- tests ---

    @Test
    void stringValuesAreConvertedToTheParameterType() {
        try (var ctx = new AnnotationConfigApplicationContext(OrderRepo.class, OrderService.class)) {
            var s = ctx.getBean(OrderService.class);
            assertEquals(100, s.getMax());
            assertTrue(s.isAudit());
        }
    }

    @Test
    void referenceIsTheSameSingletonInstance() {
        try (var ctx = new AnnotationConfigApplicationContext(OrderService.class, OrderRepo.class)) {
            assertSame(ctx.getBean(OrderRepo.class), ctx.getBean(OrderService.class).getRepo());
        }
    }

    @Test
    void plainSpringInjectsAnUnresolvedPlaceholderLiterally() {
        try (var ctx = new AnnotationConfigApplicationContext(OrderRepo.class, OrderService.class)) {
            assertEquals("${orders.region}", ctx.getBean(OrderService.class).getRegion());
        }
    }

    @Test
    void withPlaceholderConfigurerAnUnresolvedPlaceholderFailsStartup() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean(PropertySourcesPlaceholderConfigurer.class);
        ctx.registerBean(OrderRepo.class);
        ctx.registerBean(OrderService.class);
        var e = assertThrows(BeanCreationException.class, ctx::refresh);
        var root = NestedExceptionUtils.getMostSpecificCause(e);
        assertInstanceOf(IllegalArgumentException.class, root);
        System.out.println("strict placeholder -> " + root.getMessage());
    }

    @Test
    void unresolvedPlaceholderIntoIntFailsAtConversion() {
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class,
                () -> new AnnotationConfigApplicationContext(NeedsInt.class));
        assertInstanceOf(TypeMismatchException.class, e.getCause());
        System.out.println("placeholder into int -> " + e.getCause().getMessage());
    }

    @Test
    void durationFailsWithoutAConverter() {
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class,
                () -> new AnnotationConfigApplicationContext(NeedsDuration.class));
        assertInstanceOf(ConversionNotSupportedException.class, e.getCause());
        System.out.println("Duration, no ConversionService -> " + e.getCause().getMessage());
    }

    @Test
    void durationFailsEvenWithDefaultConversionService() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.getBeanFactory().setConversionService(new DefaultConversionService());
        ctx.registerBean(NeedsDuration.class);
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        System.out.println("Duration, DefaultConversionService -> " + e.getCause().getMessage());
    }

    @Test
    void durationWorksWithARegisteredConverter() {
        var conversion = new DefaultConversionService();
        conversion.addConverter(String.class, Duration.class, Duration::parse);
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().setConversionService(conversion);
            ctx.registerBean(NeedsDuration.class);
            ctx.refresh();
            assertEquals(Duration.ofSeconds(10), ctx.getBean(NeedsDuration.class).timeout);
        }
    }

    @Test
    void constructorCycleFails() {
        var e = assertThrows(UnsatisfiedDependencyException.class,
                () -> new AnnotationConfigApplicationContext(A.class, B.class));
        var root = NestedExceptionUtils.getMostSpecificCause(e);
        assertInstanceOf(BeanCurrentlyInCreationException.class, root);
        System.out.println("cycle -> " + root.getMessage());
    }
}

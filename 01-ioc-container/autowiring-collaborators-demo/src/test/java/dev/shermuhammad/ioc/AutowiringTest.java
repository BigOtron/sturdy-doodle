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
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.beans.factory.config.AutowireCapableBeanFactory.*;

class AutowiringTest {

    // --- Explicit vs autowired -------------------------------------------------------------

    @Test
    void explicitWiringPicksOneOfTwoBeansWithoutAnyQualifier() {
        try (var ctx = new AnnotationConfigApplicationContext(TwoReposConfig.class)) {
            var memRepo = ctx.getBean("memRepo");
            assertSame(memRepo, ctx.getBean("explicitCtorService", CtorService.class).repo());
            assertSame(memRepo, ctx.getBean("explicitSetterService", SetterService.class).repo());
        }
    }

    @Test
    void aRuntimeBeanReferenceIsResolvedByNameOnly() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean("refSetterService", SetterService.class,
                    bd -> bd.getPropertyValues().add("repo", new RuntimeBeanReference("jdbcRepo")));
            ctx.refresh();
            assertSame(ctx.getBean("jdbcRepo"), ctx.getBean("refSetterService", SetterService.class).repo());
        }
    }

    @Test
    void anAutowiredConstructorWithTwoCandidatesFails() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.register(TwoReposConfig.class);
        ctx.registerBean("ctorService", CtorService.class);
        var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NoUniqueBeanDefinitionException.class, ex.getCause());
    }

    @Test
    void aQualifierNarrowsConstructorSetterAndFieldInjectionAlike() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean(QualifiedCtorService.class);
            ctx.registerBean(AutowiredSetterService.class);
            ctx.registerBean(AutowiredFieldService.class);
            ctx.refresh();
            var jdbcRepo = ctx.getBean("jdbcRepo");
            assertSame(jdbcRepo, ctx.getBean(QualifiedCtorService.class).repo());
            assertSame(jdbcRepo, ctx.getBean(AutowiredSetterService.class).repo());
            assertSame(jdbcRepo, ctx.getBean(AutowiredFieldService.class).repo());
        }
    }

    @Test
    void annotationAutowiringRunsWithAutowireModeNo() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(TwoReposConfig.class);
            ctx.registerBean("autowiredSetterService", AutowiredSetterService.class);
            ctx.refresh();
            var bd = (AbstractBeanDefinition) ctx.getBeanFactory().getBeanDefinition("autowiredSetterService");
            assertEquals(AUTOWIRE_NO, bd.getAutowireMode());
            assertNotNull(ctx.getBean(AutowiredSetterService.class).repo());
        }
    }

    @Test
    void aBeanMethodParameterIsAutowiredAndItsNameIsInvisibleWithoutDashParameters() throws Exception {
        var svc = ParamNameConfig.class.getMethod("svc", OrderRepo.class);
        assertNull(new DefaultParameterNameDiscoverer().getParameterNames(svc));
        var ctx = new AnnotationConfigApplicationContext();
        ctx.register(ParamNameConfig.class);
        var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NoUniqueBeanDefinitionException.class, ex.getCause());
    }

    // --- Definition-level autowire modes (bare factory, plain JavaBeans) -------------------

    @Test
    void modeNoInjectsNothing() {
        var car = Garage.withCar(AUTOWIRE_NO).getBean(Car.class);
        assertNull(car.getEngine());
        assertNull(car.getRadio());
        assertNull(car.getSpeakers());
    }

    @Test
    void byNameMatchesPropertyNameToBeanNameAndSkipsSimpleTypes() {
        var bf = Garage.withCar(AUTOWIRE_BY_NAME);
        var car = bf.getBean(Car.class);
        assertSame(bf.getBean("engine"), car.getEngine()); // property "engine" = bean "engine"
        assertNull(car.getRadio());                         // the Radio bean is called "fmRadio"
        assertNull(car.getModel());                         // a String bean "model" exists, still skipped
    }

    @Test
    void byTypeFillsEverySetterWithOneMatchAndCollectsLists() {
        var bf = Garage.withCar(AUTOWIRE_BY_TYPE);
        var car = bf.getBean(Car.class);
        assertSame(bf.getBean("engine"), car.getEngine());
        assertSame(bf.getBean("fmRadio"), car.getRadio());
        assertEquals(List.of(bf.getBean("frontSpeaker"), bf.getBean("rearSpeaker")), car.getSpeakers());
        assertNull(car.getModel());
    }

    @Test
    void byTypeWithTwoCandidatesIsFatal() {
        var bf = Garage.withCar(AUTOWIRE_BY_TYPE);
        Garage.addTurboEngine(bf);
        var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, () -> bf.getBean(Car.class));
        assertInstanceOf(NoUniqueBeanDefinitionException.class, ex.getCause());
    }

    @Test
    void anExplicitPropertyValueBeatsAutowiring() {
        var bf = Garage.withCar(AUTOWIRE_BY_TYPE);
        Garage.addTurboEngine(bf);
        bf.getBeanDefinition("car").getPropertyValues().add("engine", new RuntimeBeanReference("turboEngine"));
        assertSame(bf.getBean("turboEngine"), bf.getBean(Car.class).getEngine());
    }

    @Test
    void autowireCandidateFalseHidesFromByTypeButNotFromByName() {
        var byType = Garage.withCar(AUTOWIRE_BY_TYPE);
        byType.getBeanDefinition("engine").setAutowireCandidate(false);
        assertNull(byType.getBean(Car.class).getEngine());

        var byName = Garage.withCar(AUTOWIRE_BY_NAME);
        byName.getBeanDefinition("engine").setAutowireCandidate(false);
        assertSame(byName.getBean("engine"), byName.getBean(Car.class).getEngine());
    }

    @Test
    void aBeanThatIsNotACandidateStillGetsItsOwnDependencies() {
        var bf = Garage.withCar(AUTOWIRE_BY_TYPE);
        bf.getBeanDefinition("car").setAutowireCandidate(false);
        assertNotNull(bf.getBean(Car.class).getEngine());
    }

    @Test
    void constructorModeNeedsExactlyOneCandidate() {
        assertNotNull(Garage.withTruck(1).getBean(Truck.class).getEngine());

        var none = assertThrowsExactly(UnsatisfiedDependencyException.class, () -> Garage.withTruck(0).getBean(Truck.class));
        assertInstanceOf(NoSuchBeanDefinitionException.class, none.getCause());

        var two = assertThrowsExactly(UnsatisfiedDependencyException.class, () -> Garage.withTruck(2).getBean(Truck.class));
        assertInstanceOf(NoUniqueBeanDefinitionException.class, two.getCause());
    }

    // --- autowireCandidate=false / defaultCandidate=false ----------------------------------

    @Test
    void autowireCandidateFalseHidesTheBeanFromInjectionButNotFromLookups() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(NotACandidateConfig.class);
            ctx.registerBean(CtorService.class);
            ctx.registerBean(AllRepos.class);
            ctx.refresh();
            var main = ctx.getBean("mainRepo");
            assertSame(main, ctx.getBean(CtorService.class).repo());
            assertEquals(List.of(main), ctx.getBean(AllRepos.class).repos());
            assertSame(main, ctx.getBean(OrderRepo.class));
            assertNotNull(ctx.getBean("auditRepo"));
            assertEquals(Set.of("mainRepo", "auditRepo"), ctx.getBeansOfType(OrderRepo.class).keySet());
            assertEquals(2, ctx.getBeanProvider(OrderRepo.class).stream().count());
        }
    }

    @Test
    void theFieldNameFallbackDoesNotBypassAutowireCandidateFalse() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(NotACandidateConfig.class);
            ctx.registerBean(NamedFieldService.class);
            ctx.refresh();
            assertSame(ctx.getBean("mainRepo"), ctx.getBean(NamedFieldService.class).repo());
        }
    }

    @Test
    void withPrimaryAndANonCandidateTheListHoldsOnlyCandidates() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("mainRepo", OrderRepo.class, () -> new OrderRepo("main"), bd -> bd.setPrimary(true));
            ctx.registerBean("auditRepo", OrderRepo.class, () -> new OrderRepo("audit"), bd -> bd.setAutowireCandidate(false));
            ctx.registerBean(AllRepos.class);
            ctx.refresh();
            assertEquals(List.of(ctx.getBean("mainRepo")), ctx.getBean(AllRepos.class).repos());
        }
    }

    @Test
    void defaultCandidateFalseIsInjectedOnlyWhereItsQualifierIsAskedFor() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(DefaultCandidateConfig.class);
            ctx.registerBean(CtorService.class);
            ctx.registerBean(AuditService.class);
            ctx.registerBean(AllRepos.class);
            ctx.refresh();
            assertSame(ctx.getBean("mainRepo"), ctx.getBean(CtorService.class).repo());
            assertSame(ctx.getBean("auditRepo"), ctx.getBean(AuditService.class).repo());
            assertEquals(List.of(ctx.getBean("mainRepo")), ctx.getBean(AllRepos.class).repos());
        }
    }

    @Test
    void aNonDefaultCandidateAloneDoesNotSatisfyAPlainInjectionPoint() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("auditRepo", OrderRepo.class, () -> new OrderRepo("audit"),
                bd -> ((AbstractBeanDefinition) bd).setDefaultCandidate(false));
        ctx.registerBean(CtorService.class);
        var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NoSuchBeanDefinitionException.class, ex.getCause());
    }
}

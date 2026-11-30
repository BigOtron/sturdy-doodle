package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.plain.EagerVisitLoggerConfig;
import dev.shermuhammad.ioc.plain.ProxiedVisitConfig;
import dev.shermuhammad.ioc.plain.Visit;
import dev.shermuhammad.ioc.plain.VisitConfig;
import dev.shermuhammad.ioc.plain.VisitLogger;
import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Failures;
import dev.shermuhammad.ioc.support.Ids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.beans.factory.support.ScopeNotActiveException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.RequestScope;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Web scopes without Spring Boot: what registers them, and what happens when nothing does. */
class WebScopesNeedWebContextTest {

    @BeforeEach
    void reset() {
        Ids.reset();
        Events.clear();
    }

    @AfterEach
    void unbind() {
        RequestContextHolder.resetRequestAttributes();
    }

    // ---- no web context: the scope is simply not registered -------------------------------------

    @Test
    void plainContextStartsButGetBeanFindsNoScope() {
        try (var ctx = new AnnotationConfigApplicationContext(VisitConfig.class)) {
            assertEquals(0, Ids.count(Visit.class), "non-singletons are not touched by refresh()");
            assertEquals(0, ctx.getBeanFactory().getRegisteredScopeNames().length);

            var ex = assertThrowsExactly(IllegalStateException.class, () -> ctx.getBean(Visit.class));
            assertEquals("No Scope registered for scope name 'request'", ex.getMessage());
        }
    }

    @Test
    void plainContextFailsAtRefreshWhenASingletonInjectsTheBean() {
        var ex = assertThrowsExactly(BeanCreationException.class,
                () -> new AnnotationConfigApplicationContext(EagerVisitLoggerConfig.class));
        Throwable root = Failures.root(ex);
        assertInstanceOf(IllegalStateException.class, root);
        assertEquals("No Scope registered for scope name 'request'", root.getMessage());
    }

    @Test
    void plainContextWithAScopedProxyFailsOnTheFirstCallInstead() {
        try (var ctx = new AnnotationConfigApplicationContext(ProxiedVisitConfig.class)) {
            VisitLogger logger = ctx.getBean(VisitLogger.class);
            var ex = assertThrowsExactly(IllegalStateException.class, logger::current);
            assertEquals("No Scope registered for scope name 'request'", ex.getMessage());
        }
    }

    // ---- registering the scopes by hand ------------------------------------------------------------

    @Test
    void registerWebApplicationScopesAddsRequestAndSessionButNotApplication() {
        try (var ctx = contextWithWebScopes(VisitConfig.class)) {
            assertEquals(Set.of("request", "session"), Set.of(ctx.getBeanFactory().getRegisteredScopeNames()));

            var ex = assertThrowsExactly(ScopeNotActiveException.class, () -> ctx.getBean(Visit.class));
            assertTrue(ex.getMessage().contains("Scope 'request' is not active for the current thread"));
            assertTrue(Failures.root(ex).getMessage().startsWith("No thread-bound request found"));
        }
    }

    @Test
    void bindingARequestToTheThreadByHandMakesTheScopeWork() {
        try (var ctx = contextWithWebScopes(VisitConfig.class)) {
            var attributes = new ServletRequestAttributes(new MockHttpServletRequest());
            RequestContextHolder.setRequestAttributes(attributes);

            Visit first = ctx.getBean(Visit.class);
            assertSame(first, ctx.getBean(Visit.class), "same 'request', same instance");

            attributes.requestCompleted();                // what FrameworkServlet does in its finally block
            assertEquals(List.of("@PreDestroy " + first.label()),
                    Events.drain().stream().filter(e -> e.startsWith("@PreDestroy")).map(e -> e.substring(0, e.indexOf(" on ")).strip()).toList());

            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
            assertNotSame(first, ctx.getBean(Visit.class), "new request, new instance");
        }
    }

    @Test
    void registeringOnlyRequestScopeByHandAlsoWorks() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.addBeanFactoryPostProcessor(bf -> bf.registerScope("request", new RequestScope()));
        ctx.register(VisitConfig.class);
        ctx.refresh();
        try (ctx) {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
            assertNotNull(ctx.getBean(Visit.class));
            assertEquals(List.of("request"), List.of(ctx.getBeanFactory().getRegisteredScopeNames()));
        }
    }

    @Test
    void anUnproxiedRequestBeanInASingletonFailsAtRefreshEvenWithTheScopeRegistered() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.addBeanFactoryPostProcessor(WebApplicationContextUtils::registerWebApplicationScopes);
        ctx.register(EagerVisitLoggerConfig.class);

        var ex = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        var notActive = Failures.find(ex, ScopeNotActiveException.class);
        assertNotNull(notActive);
        assertTrue(notActive.getMessage().contains("Scope 'request' is not active for the current thread; "
                + "consider defining a scoped proxy for this bean if you intend to refer to it from a singleton"));
    }

    // ---- a real WebApplicationContext ---------------------------------------------------------------

    @Configuration(proxyBeanMethods = false)
    static class WebsocketConfig {
        @Bean
        @Scope("websocket")
        Visit websocketVisit() {
            return new Visit();
        }
    }

    @Test
    void aWebApplicationContextRegistersRequestSessionAndApplicationButNotWebsocket() {
        var ctx = new AnnotationConfigWebApplicationContext();
        ctx.setServletContext(new MockServletContext());
        ctx.register(VisitConfig.class, WebsocketConfig.class);
        ctx.refresh();
        try (ctx) {
            assertEquals(Set.of("request", "session", "application"),
                    Set.of(ctx.getBeanFactory().getRegisteredScopeNames()));
            var ex = assertThrowsExactly(IllegalStateException.class, () -> ctx.getBean("websocketVisit"));
            assertEquals("No Scope registered for scope name 'websocket'", ex.getMessage());
        }
    }

    private static AnnotationConfigApplicationContext contextWithWebScopes(Class<?> config) {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.addBeanFactoryPostProcessor(WebApplicationContextUtils::registerWebApplicationScopes);
        ctx.register(config);
        ctx.refresh();
        return ctx;
    }
}

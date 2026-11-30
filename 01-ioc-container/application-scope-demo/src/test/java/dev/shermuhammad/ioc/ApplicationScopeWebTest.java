package dev.shermuhammad.ioc;

import com.jayway.jsonpath.JsonPath;
import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.web.ApplicationScopeApplication;
import dev.shermuhammad.ioc.web.beans.AppPreferences;
import dev.shermuhammad.ioc.web.beans.SessionNote;
import jakarta.servlet.ServletContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.scope.ScopedProxyFactoryBean;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.ScopeNotActiveException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.support.ServletContextScope;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** MockMvc tests. The context here is a GenericWebApplicationContext on a MockServletContext. */
@SpringBootTest(classes = ApplicationScopeApplication.class, properties = "demo.job.initial-delay=PT1H")
@AutoConfigureMockMvc
class ApplicationScopeWebTest {

    static final String TARGET = "scopedTarget.appPreferences";

    @Autowired
    MockMvc mvc;

    @Autowired
    ConfigurableApplicationContext ctx;

    @Autowired
    ServletContext servletContext;

    @Autowired
    AppPreferences preferences;     // the scoped proxy

    @Autowired
    SessionNote note;               // a session-scoped proxy

    @BeforeEach
    void clearEvents() {
        Events.clear();
    }

    private MvcResult prefs(MockHttpSession session) throws Exception {
        return mvc.perform(get("/prefs").session(session)).andExpect(status().isOk()).andReturn();
    }

    private static String seen(MvcResult result) throws Exception {
        return label(JsonPath.read(result.getResponse().getContentAsString(), "$.controllerSees"));
    }

    // ---- one instance per ServletContext ------------------------------------------------------------

    @Test
    void everySessionAndRequestSeesTheSameInstance() throws Exception {
        MvcResult alice = prefs(new MockHttpSession());
        MvcResult bob = prefs(new MockHttpSession());

        assertEquals(seen(alice), seen(bob));
        assertEquals(preferences.label(), seen(bob));
    }

    @Test
    void usingItDoesNotCreateAnHttpSession() throws Exception {
        MvcResult result = mvc.perform(get("/prefs")).andReturn();
        assertNull(result.getRequest().getSession(false));
    }

    // ---- where it lives -----------------------------------------------------------------------------

    @Test
    void theRawTargetIsAServletContextAttributeNamedAfterTheTargetBean() {
        String label = preferences.label();                       // make sure it exists

        AppPreferences target = assertInstanceOf(AppPreferences.class, servletContext.getAttribute(TARGET));
        assertFalse(AopUtils.isAopProxy(target), "the ServletContext holds the target, not the proxy");
        assertEquals(label, target.label());
        assertNull(servletContext.getAttribute("appPreferences"), "nothing under the proxy's name");
    }

    @Test
    void theScopeObjectItselfIsAlsoAServletContextAttribute() {
        Object attribute = servletContext.getAttribute(ServletContextScope.class.getName());
        assertInstanceOf(ServletContextScope.class, attribute);
        assertSame(ctx.getBeanFactory().getRegisteredScope("application"), attribute);
    }

    @Test
    void applicationScopeIsShorthandForScopeApplicationWithATargetClassProxy() {
        Scope scope = AnnotatedElementUtils.findMergedAnnotation(AppPreferences.class, Scope.class);
        assertNotNull(scope);
        assertEquals("application", scope.scopeName());
        assertEquals(ScopedProxyMode.TARGET_CLASS, scope.proxyMode());
    }

    @Test
    void twoBeanDefinitionsASingletonProxyAndAnApplicationScopedTarget() {
        BeanDefinition proxyDef = ctx.getBeanFactory().getBeanDefinition("appPreferences");
        BeanDefinition targetDef = ctx.getBeanFactory().getBeanDefinition(TARGET);

        assertTrue(proxyDef.isSingleton());
        assertEquals(ScopedProxyFactoryBean.class.getName(), proxyDef.getBeanClassName());
        assertEquals("application", targetDef.getScope());
        assertFalse(targetDef.isAutowireCandidate());
        assertTrue(AopUtils.isCglibProxy(preferences));
    }

    // ---- no request needed ----------------------------------------------------------------------------

    @Test
    void worksOnAThreadWithNoBoundRequest() throws Exception {
        String expected = preferences.label();
        String[] result = new String[2];
        Thread worker = new Thread(() -> {
            result[0] = String.valueOf(RequestContextHolder.getRequestAttributes());
            result[1] = preferences.label();
        });
        worker.start();
        worker.join();

        assertEquals("null", result[0], "no request bound to this thread");
        assertEquals(expected, result[1]);
    }

    @Test
    void aSessionScopedBeanFailsOnTheSameKindOfThread() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<String> application = pool.submit(preferences::label);
            Future<String> session = pool.submit(note::getText);

            assertEquals(preferences.label(), application.get());
            var ex = assertThrows(java.util.concurrent.ExecutionException.class, session::get);
            var notActive = assertInstanceOf(ScopeNotActiveException.class, ex.getCause());
            assertTrue(notActive.getMessage().contains("Scope 'session' is not active for the current thread"));
            var cause = assertInstanceOf(IllegalStateException.class, notActive.getCause());
            assertTrue(cause.getMessage().startsWith("No thread-bound request found"), cause.getMessage());
        } finally {
            pool.shutdown();
        }
    }

    // ---- traps ---------------------------------------------------------------------------------------

    @Test
    void removingTheAttributeByHandSilentlyCreatesANewInstance() {
        String before = preferences.label();

        servletContext.removeAttribute(TARGET);                 // e.g. a legacy "reset" servlet
        String after = preferences.label();

        assertNotEquals(before, after);
        assertEquals(0, Events.count("@PreDestroy"), "nobody destroyed the old one");
    }

    /** ServletContextScope.get() is check-then-act with no lock (SessionScope locks on the session mutex). */
    @Test
    void concurrentFirstAccessCanCreateMoreThanOneInstance() throws Exception {
        int threads = 8;
        int roundsWithDuplicates = 0;
        for (int round = 0; round < 10 && roundsWithDuplicates == 0; round++) {
            servletContext.removeAttribute(TARGET);
            Set<String> labels = new HashSet<>(inParallel(threads, preferences::label));
            if (labels.size() > 1) {
                roundsWithDuplicates++;
                String winner = ((AppPreferences) servletContext.getAttribute(TARGET)).label();
                assertTrue(labels.contains(winner), "the last setAttribute wins: " + winner + " of " + labels);
            }
        }
        assertTrue(roundsWithDuplicates > 0, "no duplicate creation in 10 rounds of " + threads + " threads");
    }

    private static List<String> inParallel(int threads, Callable<String> task) throws Exception {
        var barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return task.call();
                }));
            }
            List<String> results = new ArrayList<>();
            for (Future<String> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }

    private static String label(String seen) {
        return seen.substring(0, seen.indexOf(' '));
    }
}

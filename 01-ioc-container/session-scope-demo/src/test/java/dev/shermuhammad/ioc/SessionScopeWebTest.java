package dev.shermuhammad.ioc;

import com.jayway.jsonpath.JsonPath;
import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.web.SessionScopeApplication;
import dev.shermuhammad.ioc.web.beans.UserPreferences;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.scope.ScopedProxyFactoryBean;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.request.DestructionCallbackBindingListener;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.HttpSessionMutexListener;
import org.springframework.web.util.WebUtils;

import java.util.ArrayList;
import java.util.List;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = SessionScopeApplication.class)
@AutoConfigureMockMvc
class SessionScopeWebTest {

    static final String TARGET = "scopedTarget.userPreferences";

    @Autowired
    MockMvc mvc;

    @Autowired
    ConfigurableApplicationContext ctx;

    @Autowired
    UserPreferences preferences;      // the scoped proxy

    @BeforeEach
    void clearEvents() {
        Events.clear();
    }

    private MvcResult perform(String path, MockHttpSession session) throws Exception {
        var builder = get(path);
        if (session != null) {
            builder.session(session);
        }
        return mvc.perform(builder).andExpect(status().isOk()).andReturn();
    }

    private String prefs(MockHttpSession session) throws Exception {
        return JsonPath.read(perform("/prefs", session).getResponse().getContentAsString(), "$.controllerSees");
    }

    // ---- one instance per session ---------------------------------------------------------------

    @Test
    void sameSessionGetsTheSameInstanceAcrossRequests() throws Exception {
        var session = new MockHttpSession();
        String first = prefs(session);
        perform("/prefs/theme?value=dark", session);
        String third = prefs(session);

        assertEquals(label(first), label(third));
        assertTrue(third.endsWith("theme=dark"), "state set in request 2 is visible in request 3");
    }

    @Test
    void differentSessionsGetDifferentInstances() throws Exception {
        assertNotEquals(label(prefs(new MockHttpSession())), label(prefs(new MockHttpSession())));
    }

    @Test
    void theServiceSeesTheSameTargetAsTheController() throws Exception {
        String body = perform("/prefs", new MockHttpSession()).getResponse().getContentAsString();
        assertEquals(JsonPath.read(body, "$.controllerSees"), (String) JsonPath.read(body, "$.serviceSees"));
    }

    // ---- where the instance lives -----------------------------------------------------------------

    @Test
    void theFirstProxyCallCreatesTheSession() throws Exception {
        assertNull(perform("/ping", null).getRequest().getSession(false), "nothing session-scoped touched");
        assertNotNull(perform("/prefs", null).getRequest().getSession(false), "the proxy call created it");
    }

    @Test
    void theTargetAndItsDestructionCallbackAreSessionAttributes() throws Exception {
        var session = new MockHttpSession();
        String seen = prefs(session);

        UserPreferences target = assertInstanceOf(UserPreferences.class, session.getAttribute(TARGET));
        assertFalse(AopUtils.isAopProxy(target), "the session holds the raw target, not the proxy");
        assertEquals(label(seen), target.label());
        assertInstanceOf(DestructionCallbackBindingListener.class,
                session.getAttribute(ServletRequestAttributes.DESTRUCTION_CALLBACK_NAME_PREFIX + TARGET));
    }

    @Test
    void sessionScopeIsShorthandForScopeSessionWithATargetClassProxy() {
        Scope scope = AnnotatedElementUtils.findMergedAnnotation(UserPreferences.class, Scope.class);
        assertNotNull(scope);
        assertEquals("session", scope.scopeName());
        assertEquals(ScopedProxyMode.TARGET_CLASS, scope.proxyMode());
    }

    @Test
    void twoBeanDefinitionsASingletonProxyAndASessionScopedTarget() {
        BeanDefinition proxyDef = ctx.getBeanFactory().getBeanDefinition("userPreferences");
        BeanDefinition targetDef = ctx.getBeanFactory().getBeanDefinition(TARGET);

        assertTrue(proxyDef.isSingleton());
        assertEquals(ScopedProxyFactoryBean.class.getName(), proxyDef.getBeanClassName());
        assertEquals("session", targetDef.getScope());
        assertFalse(targetDef.isAutowireCandidate());
        assertTrue(AopUtils.isCglibProxy(preferences));
    }

    // ---- lifecycle -----------------------------------------------------------------------------------

    @Test
    void preDestroyRunsWhenTheSessionIsInvalidated() throws Exception {
        var session = new MockHttpSession();
        String label = label(prefs(session));
        perform("/prefs/theme?value=dark", session);
        assertEquals(0, Events.count("@PreDestroy"), "request end does not destroy a session bean");

        perform("/logout", session);

        assertTrue(session.isInvalid());
        assertEquals(1, Events.count("@PreDestroy " + label + " theme=dark"), Events.drain().toString());
        assertNotEquals(label, label(prefs(new MockHttpSession())));
    }

    /** @PreDestroy hangs off the callback attribute, not off the bean's own attribute. */
    @Test
    void removingOnlyTheBeanAttributeSkipsPreDestroyUntilTheCallbackIsReplaced() throws Exception {
        var session = new MockHttpSession();
        String first = label(prefs(session));

        session.removeAttribute(TARGET);                       // e.g. a hand-written "reset" endpoint
        assertEquals(0, Events.count("@PreDestroy"), "nothing unbound the callback");

        String second = label(prefs(session));                 // new target, new callback overwrites the old one
        assertNotEquals(first, second);
        assertEquals(1, Events.count("@PreDestroy " + first), "the old callback ran only when it was replaced");
    }

    @Test
    void springWritesAccessedSessionBeansBackAtTheEndOfEveryRequest() throws Exception {
        var session = new CountingSession();
        prefs(session);
        assertEquals(2, session.setAttributeCalls(TARGET), "created + re-set at request end");
        assertEquals(1, session.setAttributeCalls(ServletRequestAttributes.DESTRUCTION_CALLBACK_NAME_PREFIX + TARGET));

        session.calls.clear();
        prefs(session);
        assertEquals(1, session.setAttributeCalls(TARGET), "only the re-set at request end");

        session.calls.clear();
        perform("/ping", session);
        assertEquals(0, session.setAttributeCalls(TARGET), "not accessed in this request, not re-set");
    }

    // ---- concurrency ------------------------------------------------------------------------------------

    @Test
    void withoutAMutexListenerTheSessionItselfIsTheMutex() {
        var session = new MockHttpSession();
        assertSame(session, WebUtils.getSessionMutex(session));

        new HttpSessionMutexListener().sessionCreated(new jakarta.servlet.http.HttpSessionEvent(session));
        Object mutex = session.getAttribute(WebUtils.SESSION_MUTEX_ATTRIBUTE);
        assertNotNull(mutex);
        assertSame(mutex, WebUtils.getSessionMutex(session));
    }

    @Test
    void concurrentFirstAccessStillCreatesExactlyOneInstance() throws Exception {
        var session = new MockHttpSession();
        List<String> labels = inParallel(16, "/prefs", session, "$.controllerSees");

        assertEquals(1, labels.stream().map(SessionScopeWebTest::label).distinct().count(), labels.toString());
        assertEquals(1, Events.count("new UserPreferences"));
    }

    @Test
    void concurrentRequestsInOneSessionCorruptTheSharedArrayList() throws Exception {
        int threads = 8;
        int adds = 50_000;
        int lossyRounds = 0;
        for (int round = 0; round < 5 && lossyRounds == 0; round++) {
            var session = new MockHttpSession();
            inParallel(threads, "/prefs/add?n=" + adds, session, "$.result");
            int count = Integer.parseInt(perform("/prefs/count", session).getResponse().getContentAsString());
            if (count != threads * adds) {
                lossyRounds++;
            }
        }
        assertTrue(lossyRounds > 0, "no lost update in 5 rounds of " + threads + " x " + adds);
    }

    @Test
    void theSameCodeIsSafeInRequestScope() throws Exception {
        List<String> results = inParallel(8, "/cart/add?n=50000", new MockHttpSession(), "$.result");
        assertEquals(List.of("size=50000"), results.stream().distinct().toList());
    }

    private List<String> inParallel(int threads, String path, MockHttpSession session, String jsonPath) throws Exception {
        var barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return JsonPath.<String>read(perform(path, session).getResponse().getContentAsString(), jsonPath);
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

    /** Records every setAttribute call, which a real container would report as attributeAdded/Replaced. */
    static class CountingSession extends MockHttpSession {
        final List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public void setAttribute(String name, Object value) {
            calls.add(name);
            super.setAttribute(name, value);
        }

        long setAttributeCalls(String name) {
            return calls.stream().filter(name::equals).count();
        }
    }
}

package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import dev.shermuhammad.ioc.web.ApplicationScopeApplication;
import dev.shermuhammad.ioc.web.SecondContext;
import dev.shermuhammad.ioc.web.beans.AppPreferences;
import dev.shermuhammad.ioc.web.beans.AppStats;
import jakarta.servlet.ServletContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.context.support.ServletContextScope;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each test starts its own Boot app on a real embedded Tomcat (random port) and closes it itself. */
class RealTomcatTest {

    static final String TARGET = "scopedTarget.appPreferences";

    final List<AutoCloseable> toClose = new ArrayList<>();
    final HttpClient http = HttpClient.newHttpClient();
    ServletWebServerApplicationContext root;
    ServletContext sc;

    @BeforeEach
    void reset() {
        Events.clear();
        Ids.reset();
    }

    @AfterEach
    void closeEverything() throws Exception {
        for (int i = toClose.size() - 1; i >= 0; i--) {
            toClose.get(i).close();
        }
    }

    void start(String... properties) {
        List<String> props = new ArrayList<>(List.of("server.port=0", "logging.level.root=WARN",
                "demo.job.initial-delay=PT1H"));
        props.addAll(List.of(properties));
        root = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ApplicationScopeApplication.class)
                .bannerMode(Banner.Mode.OFF).logStartupInfo(false)
                .properties(props.toArray(String[]::new)).run();
        toClose.add(root);
        sc = root.getServletContext();
    }

    String get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + root.getWebServer().getPort() + path)).build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    // ---- laziness -----------------------------------------------------------------------------------

    @Test
    void createdOnTheFirstProxyCallNotDuringRefresh() throws Exception {
        start();
        assertEquals(1, Ids.count(AppStats.class), "the singleton is created eagerly");
        assertEquals(0, Ids.count(AppPreferences.class), "the application-scoped bean is not");
        assertNull(sc.getAttribute(TARGET));

        get("/prefs");
        assertEquals(1, Ids.count(AppPreferences.class));
        assertNotNull(sc.getAttribute(TARGET));
    }

    // ---- non-Spring code -----------------------------------------------------------------------------

    @Test
    void aPlainServletReadsTheTargetFromTheServletContext() throws Exception {
        start();
        assertTrue(get("/legacy").endsWith("= null"), "not created yet");

        get("/prefs/theme?value=dark");
        assertTrue(get("/legacy").endsWith("= AppPreferences#1 theme=dark"));
    }

    // ---- @Scheduled ---------------------------------------------------------------------------------------

    @Test
    void aScheduledJobCanUseItButNotASessionScopedBean() throws Exception {
        start("demo.job.initial-delay=PT0.1S");
        long deadline = System.currentTimeMillis() + 5_000;
        while (Events.count("job:") < 2 && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        List<String> jobEvents = Events.drain().stream().filter(e -> e.startsWith("job:")).toList();
        assertTrue(jobEvents.get(0).startsWith("job: application bean -> AppPreferences#1"), jobEvents.toString());
        assertTrue(jobEvents.get(1).startsWith("job: session bean     -> ScopeNotActiveException"), jobEvents.toString());
    }

    // ---- destruction ---------------------------------------------------------------------------------------

    @Test
    void embeddedBootNeverRunsPreDestroyOnApplicationScopedBeans() throws Exception {
        start();
        get("/prefs");
        root.close();

        assertEquals(1, Events.count("@PreDestroy AppStats"), "the singleton is destroyed");
        assertEquals(0, Events.count("@PreDestroy AppPreferences"), "the application-scoped bean is not");
    }

    @Test
    void registeringContextCleanupListenerRestoresPreDestroy() throws Exception {
        start("demo.cleanup-listener=true");
        get("/prefs");
        root.close();

        assertEquals(1, Events.count("@PreDestroy AppPreferences#1"), Events.drain().toString());
    }

    @Test
    void aSecondContextOverwritesTheScopeAttributeSoTheCleanupListenerMissesRootBeans() throws Exception {
        start("demo.cleanup-listener=true");
        get("/prefs");                                         // created through the root's scope
        Object rootScope = sc.getAttribute(ServletContextScope.class.getName());
        var child = SecondContext.create(root, sc, AppPreferences.class);
        toClose.add(child);

        assertNotSame(rootScope, sc.getAttribute(ServletContextScope.class.getName()));
        child.close();
        root.close();
        assertEquals(0, Events.count("@PreDestroy AppPreferences"), Events.drain().toString());
    }

    @Test
    void removingTheAttributeDropsTheOldDestructionCallback() throws Exception {
        start("demo.cleanup-listener=true");
        get("/prefs");
        sc.removeAttribute(TARGET);
        get("/prefs");                                         // #2 replaces #1's callback in the scope's map
        root.close();

        assertEquals(0, Events.count("@PreDestroy AppPreferences#1"), "leaked");
        assertEquals(1, Events.count("@PreDestroy AppPreferences#2"));
    }

    // ---- two contexts, one ServletContext ---------------------------------------------------------------

    @Test
    void twoContextsShareTheInstanceAndTheFirstToCreateItWins() throws Exception {
        start();
        AnnotationConfigWebApplicationContext child = SecondContext.create(root, sc, AppPreferences.class, AppStats.class);
        toClose.add(child);

        AppPreferences viaChild = child.getBean(AppPreferences.class);
        assertEquals("child", viaChild.createdBy(), "the child touched it first, so the child's definition built it");
        assertTrue(get("/prefs").contains(viaChild.label()), "the root's controller gets the child's instance");
        assertEquals("child", root.getBean(AppPreferences.class).createdBy());
        assertEquals(1, Ids.count(AppPreferences.class));

        assertNotEquals(root.getBean(AppStats.class).label(), child.getBean(AppStats.class).label(),
                "singletons are per context");
    }

    @Configuration
    @Import(AppPreferences.class)       // imported classes are named by their fully qualified class name
    static class ImportingConfig {
    }

    @Test
    void sharingIsByBeanNameSoADifferentNameMeansADifferentInstance() throws Exception {
        start();
        get("/prefs");
        AnnotationConfigWebApplicationContext child = SecondContext.create(root, sc, ImportingConfig.class);
        toClose.add(child);

        String fqcn = AppPreferences.class.getName();
        AppPreferences viaChild = child.getBean(fqcn, AppPreferences.class);
        assertEquals("AppPreferences#2", viaChild.label());
        assertInstanceOf(AppPreferences.class, sc.getAttribute("scopedTarget." + fqcn));
        assertSame(sc.getAttribute("scopedTarget." + fqcn), unwrap(viaChild));
    }

    private static Object unwrap(AppPreferences proxy) throws Exception {
        return ((org.springframework.aop.framework.Advised) proxy).getTargetSource().getTarget();
    }
}

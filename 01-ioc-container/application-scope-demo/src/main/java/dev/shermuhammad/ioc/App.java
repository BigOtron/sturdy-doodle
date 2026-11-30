package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import dev.shermuhammad.ioc.web.ApplicationScopeApplication;
import dev.shermuhammad.ioc.web.SecondContext;
import dev.shermuhammad.ioc.web.beans.AppPreferences;
import dev.shermuhammad.ioc.web.beans.AppStats;
import jakarta.servlet.ServletContext;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.context.support.ServletContextScope;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

public class App {

    static final String TARGET = "scopedTarget.appPreferences";
    static final String SCOPE_ATTRIBUTE = ServletContextScope.class.getName();

    static String base;

    public static void main(String[] args) throws Exception {
        ConfigurableApplicationContext ctx = new SpringApplicationBuilder(ApplicationScopeApplication.class)
                .bannerMode(Banner.Mode.OFF)
                .logStartupInfo(false)
                .properties("server.port=0", "logging.level.root=WARN", "demo.job.initial-delay=PT1.5S")
                .run();
        base = "http://localhost:" + ctx.getEnvironment().getProperty("local.server.port");
        ServletContext sc = ((WebApplicationContext) ctx).getServletContext();
        HttpClient alice = HttpClient.newHttpClient();
        HttpClient bob = HttpClient.newHttpClient();

        afterStartup(ctx, sc);
        firstCall(alice, sc);
        sharedByEveryone(alice, bob);
        nonSpringCode(bob);
        noRequestNeeded(ctx);
        AnnotationConfigWebApplicationContext child = secondContext(ctx, sc);
        removedByHand(alice, sc);
        shutdown(ctx, child, sc);
    }

    // ---- 1. after startup ----------------------------------------------------------------------------

    static void afterStartup(ConfigurableApplicationContext ctx, ServletContext sc) {
        System.out.println("== 1. After startup: the singleton exists, the application-scoped bean does not ==");
        Events.drain().forEach(e -> System.out.println("    " + e));
        System.out.printf("  %-52s = %d%n", "AppStats created during startup", Ids.count(AppStats.class));
        System.out.printf("  %-52s = %d%n", "AppPreferences created during startup", Ids.count(AppPreferences.class));
        ConfigurableListableBeanFactory bf = ctx.getBeanFactory();
        for (String name : new String[] {"appPreferences", TARGET}) {
            BeanDefinition def = bf.getBeanDefinition(name);
            System.out.printf("  %-30s scope=%-11s class=%s%n", "'" + name + "'",
                    def.getScope().isEmpty() ? "singleton" : def.getScope(), shortName(def.getBeanClassName()));
        }
        Object proxy = ctx.getBean("appPreferences");
        System.out.printf("  %-52s = %s%n", "getBean(\"appPreferences\").getClass()", proxy.getClass().getSimpleName());
        System.out.printf("  %-52s = %s%n", "AopUtils.isCglibProxy(..)", AopUtils.isCglibProxy(proxy));
        System.out.printf("  %-52s = %s%n", "sc.getAttribute(\"" + TARGET + "\")", sc.getAttribute(TARGET));
        System.out.printf("  %-52s = %s%n", "sc.getAttribute(ServletContextScope.class.getName())",
                shortName(sc.getAttribute(SCOPE_ATTRIBUTE).getClass().getName()));
        System.out.printf("  %-52s = %s%n", "... same object as getRegisteredScope(\"application\")",
                sc.getAttribute(SCOPE_ATTRIBUTE) == bf.getRegisteredScope("application"));
        System.out.println();
    }

    // ---- 2. the first proxy call creates it --------------------------------------------------------

    static void firstCall(HttpClient alice, ServletContext sc) throws Exception {
        System.out.println("== 2. The first call through the proxy creates it, and stores it in the ServletContext ==");
        call("alice", alice, "/ping");
        call("alice", alice, "/prefs");
        Object target = sc.getAttribute(TARGET);
        System.out.printf("  %-52s = %s%n", "sc.getAttribute(\"" + TARGET + "\")",
                target instanceof AppPreferences p ? p.describe() : target);
        System.out.printf("  %-52s = %s%n", "... is a proxy?", AopUtils.isAopProxy(target));
        System.out.println();
    }

    // ---- 3. one instance for every client ----------------------------------------------------------

    static void sharedByEveryone(HttpClient alice, HttpClient bob) throws Exception {
        System.out.println("== 3. One instance for every request, session and client ==");
        call("alice", alice, "/prefs/theme?value=dark");
        call("bob", bob, "/prefs");
        System.out.println("AppPreferences created so far = " + Ids.count(AppPreferences.class));
        System.out.println();
    }

    // ---- 4. non-Spring code ----------------------------------------------------------------------------

    static void nonSpringCode(HttpClient bob) throws Exception {
        System.out.println("== 4. A plain HttpServlet (not a Spring bean) reads it from the ServletContext ==");
        call("bob", bob, "/legacy");
        System.out.println();
    }

    // ---- 5. no request needed ------------------------------------------------------------------------

    static void noRequestNeeded(ConfigurableApplicationContext ctx) throws Exception {
        System.out.println("== 5. No HTTP request needed: main thread and a @Scheduled job ==");
        AppPreferences proxy = ctx.getBean(AppPreferences.class);
        System.out.printf("  %-52s = %s%n", "[" + Thread.currentThread().getName() + "] proxy.describe()", proxy.describe());
        while (Events.count("job:") < 2) {
            Thread.sleep(50);
        }
        Events.drain().forEach(e -> System.out.println("    " + e));
        System.out.println();
    }

    // ---- 6. a second Spring context on the same ServletContext -------------------------------------

    static AnnotationConfigWebApplicationContext secondContext(ConfigurableApplicationContext root, ServletContext sc) {
        System.out.println("== 6. A second Spring context on the same ServletContext (like a 2nd DispatcherServlet) ==");
        Object rootScope = sc.getAttribute(SCOPE_ATTRIBUTE);
        // its OWN bean definitions for both classes, under the same bean names as in the root
        AnnotationConfigWebApplicationContext child = SecondContext.create(root, sc, AppPreferences.class, AppStats.class);
        Events.drain().forEach(e -> System.out.println("    " + e));

        AppPreferences inRoot = root.getBean(AppPreferences.class);
        AppPreferences inChild = child.getBean(AppPreferences.class);
        System.out.printf("  %-52s = %s%n", "child defines its own 'appPreferences'?", child.getBeanFactory().containsBeanDefinition("appPreferences"));
        System.out.printf("  %-52s = %s, created by '%s'%n", "root  proxy -> target", inRoot.describe(), inRoot.createdBy());
        System.out.printf("  %-52s = %s, created by '%s'%n", "child proxy -> target", inChild.describe(), inChild.createdBy());
        System.out.printf("  %-52s = %s%n", "same proxy object?", inRoot == inChild);
        System.out.printf("  %-52s = %s / %s%n", "singleton AppStats: root / child",
                root.getBean(AppStats.class).label(), child.getBean(AppStats.class).label());
        System.out.printf("  %-52s = %s%n", "ServletContextScope attribute still root's?", sc.getAttribute(SCOPE_ATTRIBUTE) == rootScope);
        System.out.println();
        return child;
    }

    // ---- 7. somebody else removes the attribute --------------------------------------------------------

    static void removedByHand(HttpClient alice, ServletContext sc) throws Exception {
        System.out.println("== 7. Non-Spring code removes the attribute: a new instance, no @PreDestroy ==");
        System.out.println("sc.removeAttribute(\"" + TARGET + "\")");
        sc.removeAttribute(TARGET);
        call("alice", alice, "/prefs");
        System.out.println();
    }

    // ---- 8. shutdown -----------------------------------------------------------------------------------

    static void shutdown(ConfigurableApplicationContext root, ConfigurableApplicationContext child, ServletContext sc) {
        System.out.println("== 8. Shutdown: who runs @PreDestroy? ==");
        List<String> events = new ArrayList<>();
        System.out.println("child.close()");
        child.close();
        print(events, Events.drain());
        System.out.println("root.close()   (Boot stops the embedded Tomcat, destroying the ServletContext)");
        root.close();
        print(events, Events.drain());
        System.out.printf("  %-52s = %s%n", "sc.getAttribute(\"" + TARGET + "\") after close", sc.getAttribute(TARGET));
        System.out.printf("  %-52s = %d (instances #1 and #2 were created)%n", "@PreDestroy calls on AppPreferences",
                events.stream().filter(e -> e.startsWith("@PreDestroy AppPreferences")).count());
    }

    static void print(List<String> all, List<String> events) {
        events.forEach(e -> System.out.println("    " + e));
        all.addAll(events);
    }

    // ---- helpers ------------------------------------------------------------------------------------

    static void call(String who, HttpClient client, String path) throws Exception {
        Events.clear();
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(URI.create(base + path)).build(),
                HttpResponse.BodyHandlers.ofString());
        System.out.println(who + ": GET " + path);
        Events.drain().forEach(e -> System.out.println("    " + e));
        System.out.println("    response: " + response.body());
    }

    static String shortName(String className) {
        return className == null ? "null" : className.substring(className.lastIndexOf('.') + 1);
    }
}

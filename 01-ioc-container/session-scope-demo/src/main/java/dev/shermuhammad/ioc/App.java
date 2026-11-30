package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import dev.shermuhammad.ioc.web.SessionScopeApplication;
import dev.shermuhammad.ioc.web.beans.UserPreferences;
import org.apache.catalina.Context;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class App {

    static final int THREADS = 8;
    static final int ADDS = 100_000;

    static String base;

    public static void main(String[] args) throws Exception {
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(SessionScopeApplication.class)
                .bannerMode(Banner.Mode.OFF)
                .logStartupInfo(false)
                .properties("server.port=0", "logging.level.root=WARN")
                .run()) {
            base = "http://localhost:" + ctx.getEnvironment().getProperty("local.server.port");
            HttpClient alice = browser();
            HttpClient bob = browser();

            behindTheField(ctx);
            firstUseCreatesTheSession(alice);
            onePerSession(alice, bob);
            concurrentRequestsInOneSession(alice);
            invalidate(alice);
            timeout(ctx, bob);
        }
    }

    // ---- 1. what the container holds before any request ------------------------------------------

    static void behindTheField(ConfigurableApplicationContext ctx) {
        System.out.println("== 1. After startup: a singleton proxy, no UserPreferences yet ==");
        System.out.println("UserPreferences created during startup = " + Ids.count(UserPreferences.class));
        ConfigurableListableBeanFactory bf = ctx.getBeanFactory();
        for (String name : new String[] {"userPreferences", "scopedTarget.userPreferences"}) {
            BeanDefinition def = bf.getBeanDefinition(name);
            System.out.printf("  %-31s scope=%-9s class=%s autowireCandidate=%s%n", "'" + name + "'",
                    def.getScope().isEmpty() ? "singleton" : def.getScope(),
                    shortName(def.getBeanClassName()), def.isAutowireCandidate());
        }
        Object proxy = ctx.getBean("userPreferences");
        System.out.printf("  %-38s = %s%n", "getBean(\"userPreferences\").getClass()", proxy.getClass().getSimpleName());
        System.out.printf("  %-38s = %s%n", "AopUtils.isCglibProxy(..)", AopUtils.isCglibProxy(proxy));
        System.out.printf("  %-38s = %s%n", "registeredScopeNames", Arrays.toString(bf.getRegisteredScopeNames()));
        Context tomcatContext = (Context) ((TomcatWebServer) ((ServletWebServerApplicationContext) ctx).getWebServer())
                .getTomcat().getHost().findChildren()[0];
        System.out.printf("  %-38s = %s min%n", "Tomcat Context.getSessionTimeout()", tomcatContext.getSessionTimeout());
        System.out.println();
    }

    // ---- 2. the first proxy call creates the HttpSession --------------------------------------------

    static void firstUseCreatesTheSession(HttpClient alice) throws Exception {
        System.out.println("== 2. The first call through the proxy creates the HttpSession ==");
        call("alice", alice, "/ping");
        call("alice", alice, "/prefs");
        System.out.println();
    }

    // ---- 3. one instance per session, across requests -----------------------------------------------

    static void onePerSession(HttpClient alice, HttpClient bob) throws Exception {
        System.out.println("== 3. Same session -> same instance; another session -> another instance ==");
        call("alice", alice, "/prefs/theme?value=dark");
        call("alice", alice, "/prefs");
        call("bob", bob, "/prefs");
        System.out.println("UserPreferences created so far = " + Ids.count(UserPreferences.class));
        System.out.println();
    }

    // ---- 4. pitfall: concurrent requests share the target ------------------------------------------

    static void concurrentRequestsInOneSession(HttpClient alice) throws Exception {
        System.out.println("== 4. Pitfall: " + THREADS + " concurrent requests in ONE session, each adding "
                + ADDS + " items ==");
        System.out.println("session-scoped UserPreferences (one ArrayList shared by all " + THREADS + " requests):");
        concurrently(alice, "/prefs/add?n=" + ADDS);
        String count = send(alice, "/prefs/count").body();
        System.out.printf("  itemCount = %s, expected %d -> %s%n", count, THREADS * ADDS,
                Integer.parseInt(count) == THREADS * ADDS ? "no loss this run" : "LOST " + (THREADS * ADDS - Integer.parseInt(count)) + " updates");
        System.out.println("request-scoped RequestCart (one ArrayList per request), same session:");
        concurrently(alice, "/cart/add?n=" + ADDS);
        Events.clear();
        System.out.println();
    }

    // ---- 5. @PreDestroy on invalidate ---------------------------------------------------------------

    static void invalidate(HttpClient alice) throws Exception {
        System.out.println("== 5. session.invalidate() -> @PreDestroy ==");
        call("alice", alice, "/logout");
        call("alice", alice, "/prefs");
        System.out.println();
    }

    // ---- 6. @PreDestroy on timeout ------------------------------------------------------------------

    static void timeout(ConfigurableApplicationContext ctx, HttpClient bob) throws Exception {
        System.out.println("== 6. Session timeout -> @PreDestroy ==");
        call("bob", bob, "/prefs/expire?seconds=1");
        Thread.sleep(2_500);
        System.out.println("(2.5 s later)");
        call("bob", bob, "/prefs");
    }

    // ---- helpers ------------------------------------------------------------------------------------

    static HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    static HttpResponse<String> send(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** One request, then everything recorded while it ran (Spring writes the session back after the response). */
    static void call(String who, HttpClient client, String path) throws Exception {
        Events.clear();
        HttpResponse<String> response = send(client, path);
        settle();
        System.out.println(who + ": GET " + path);
        Events.drain().forEach(e -> System.out.println("    " + e));
        System.out.println("    Set-Cookie: " + response.headers().firstValue("set-cookie")
                .map(c -> c.substring(0, c.indexOf('=') + 7) + "...").orElse("(none)"));
        System.out.println("    response:   " + response.body());
    }

    static void concurrently(HttpClient client, String path) {
        List<CompletableFuture<HttpResponse<String>>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(client.sendAsync(HttpRequest.newBuilder(URI.create(base + path)).build(),
                    HttpResponse.BodyHandlers.ofString()));
        }
        futures.forEach(f -> System.out.println("    " + f.join().body()));
    }

    /** Waits until no new event has arrived for 100 ms. */
    static void settle() throws InterruptedException {
        long seen = -1;
        while (seen != Events.count("")) {
            seen = Events.count("");
            Thread.sleep(100);
        }
    }

    static String shortName(String className) {
        return className == null ? "null" : className.substring(className.lastIndexOf('.') + 1);
    }
}

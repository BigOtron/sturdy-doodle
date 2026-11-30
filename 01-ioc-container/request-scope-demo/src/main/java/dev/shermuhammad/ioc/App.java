package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.plain.EagerVisitLoggerConfig;
import dev.shermuhammad.ioc.plain.ProxiedVisitConfig;
import dev.shermuhammad.ioc.plain.Visit;
import dev.shermuhammad.ioc.plain.VisitConfig;
import dev.shermuhammad.ioc.plain.VisitLogger;
import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Failures;
import dev.shermuhammad.ioc.support.Ids;
import dev.shermuhammad.ioc.web.RequestScopeApplication;
import dev.shermuhammad.ioc.web.beans.LoginAction;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.ScopeNotActiveException;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.web.context.support.WebApplicationContextUtils;
import org.springframework.web.filter.RequestContextFilter;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;

public class App {

    public static void main(String[] args) throws Exception {
        noWebContext();
        webScopesRegisteredByHand();
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(RequestScopeApplication.class)
                .bannerMode(Banner.Mode.OFF)
                .logStartupInfo(false)
                .properties("server.port=0", "logging.level.root=WARN")
                .run()) {
            String base = "http://localhost:" + ctx.getEnvironment().getProperty("local.server.port");
            onePerRequest(base);
            behindTheField(ctx);
            otherThread(base);
        }
    }

    // ---- 1. a web scope in a context that knows nothing about the web ---------------------

    static void noWebContext() {
        System.out.println("== 1. Web scopes need a web-aware context ==");
        System.out.println("plain AnnotationConfigApplicationContext(VisitConfig):");
        try (var ctx = new AnnotationConfigApplicationContext(VisitConfig.class)) {
            System.out.printf("  %-34s ok, Visits created = %d%n", "refresh()", Ids.count(Visit.class));
            System.out.printf("  %-34s = %s%n", "registeredScopeNames",
                    Arrays.toString(ctx.getBeanFactory().getRegisteredScopeNames()));
            System.out.printf("  %-34s = %s%n", "getBeanDefinition(visit).scope",
                    ctx.getBeanDefinition("visit").getScope());
            try {
                ctx.getBean(Visit.class);
            } catch (IllegalStateException ex) {
                System.out.printf("  %-34s -> %s%n", "getBean(Visit.class)", ex.getClass().getSimpleName());
                System.out.println("     " + ex.getMessage());
            }
        }
        System.out.println("plain context, a singleton injects the unproxied Visit:");
        try (var ctx = new AnnotationConfigApplicationContext(EagerVisitLoggerConfig.class)) {
            System.out.println("  refresh() succeeded?!");
        } catch (RuntimeException ex) {
            System.out.printf("  %-34s -> %s%n", "refresh()", ex.getClass().getSimpleName());
            System.out.println("     root cause: " + Failures.brief(Failures.root(ex)));
        }
        System.out.println("plain context, a singleton injects a scoped proxy:");
        try (var ctx = new AnnotationConfigApplicationContext(ProxiedVisitConfig.class)) {
            System.out.printf("  %-34s ok (the proxy is a singleton)%n", "refresh()");
            try {
                ctx.getBean(VisitLogger.class).current();
            } catch (IllegalStateException ex) {
                System.out.printf("  %-34s -> %s%n", "visitLogger.current()", ex.getClass().getSimpleName());
                System.out.println("     " + ex.getMessage());
            }
        }
        System.out.println();
    }

    // ---- 2. registering the web scopes by hand ------------------------------------------------

    static void webScopesRegisteredByHand() {
        System.out.println("== 2. Registering the web scopes by hand ==");
        System.out.println("context + WebApplicationContextUtils.registerWebApplicationScopes(beanFactory):");
        var ctx = new AnnotationConfigApplicationContext();
        ctx.addBeanFactoryPostProcessor(WebApplicationContextUtils::registerWebApplicationScopes);
        ctx.register(VisitConfig.class);
        ctx.refresh();
        try (ctx) {
            ConfigurableListableBeanFactory bf = ctx.getBeanFactory();
            System.out.printf("  %-34s = %s  (no ServletContext -> no 'application')%n",
                    "registeredScopeNames", Arrays.toString(bf.getRegisteredScopeNames()));
            try {
                ctx.getBean(Visit.class);
            } catch (ScopeNotActiveException ex) {
                System.out.printf("  %-34s -> %s%n", "getBean(Visit.class) on " + Thread.currentThread().getName(),
                        Failures.brief(ex));
                System.out.println("     root cause: " + Failures.brief(Failures.root(ex)));
            }
        }
        System.out.println("same, but a singleton injects the unproxied Visit:");
        var eager = new AnnotationConfigApplicationContext();
        eager.addBeanFactoryPostProcessor(WebApplicationContextUtils::registerWebApplicationScopes);
        eager.register(EagerVisitLoggerConfig.class);
        try {
            eager.refresh();
        } catch (RuntimeException ex) {
            System.out.printf("  %-34s -> %s%n", "refresh()", ex.getClass().getSimpleName());
            System.out.println("     contains: " + Failures.brief(Failures.find(ex, ScopeNotActiveException.class)));
            System.out.println("     root cause: " + Failures.brief(Failures.root(ex)));
        }
        System.out.println();
    }

    // ---- 3. the real thing: Boot + embedded Tomcat ---------------------------------------------

    static void onePerRequest(String base) throws Exception {
        System.out.println("== 3. One LoginAction per HTTP request (Boot, embedded Tomcat) ==");
        System.out.println("LoginActions created during startup = " + Ids.count(LoginAction.class));
        HttpClient http = HttpClient.newHttpClient();
        for (String user : new String[] {"alice", "bob"}) {
            Events.clear();
            String body = get(http, base + "/login?user=" + user);
            awaitEvent("@PreDestroy");
            System.out.println("GET /login?user=" + user);
            Events.drain().forEach(e -> System.out.println("  " + e));
            System.out.println("  response: " + body);
        }
        System.out.println();
    }

    static void behindTheField(ConfigurableApplicationContext ctx) {
        System.out.println("== 4. What is really injected ==");
        ConfigurableListableBeanFactory bf = ctx.getBeanFactory();
        for (String name : new String[] {"loginAction", "scopedTarget.loginAction"}) {
            BeanDefinition def = bf.getBeanDefinition(name);
            System.out.printf("  %-26s scope=%-9s class=%s autowireCandidate=%s%n", "'" + name + "'",
                    def.getScope().isEmpty() ? "singleton" : def.getScope(),
                    shortName(def.getBeanClassName()), def.isAutowireCandidate());
        }
        Object proxy = ctx.getBean("loginAction");
        System.out.printf("  %-34s = %s%n", "getBean(\"loginAction\").getClass()", proxy.getClass().getSimpleName());
        System.out.printf("  %-34s = %s%n", "AopUtils.isCglibProxy(..)", AopUtils.isCglibProxy(proxy));
        System.out.printf("  %-34s = %s%n", "same proxy every time?", proxy == ctx.getBean(LoginAction.class));
        System.out.printf("  %-34s = %s%n", "getBeanNamesForType(LoginAction)",
                Arrays.toString(ctx.getBeanNamesForType(LoginAction.class)));
        System.out.printf("  %-34s = %s%n", "registeredScopeNames", Arrays.toString(bf.getRegisteredScopeNames()));
        System.out.printf("  %-34s = %s%n", "RequestContextFilter beans",
                Arrays.toString(ctx.getBeanNamesForType(RequestContextFilter.class)));
        System.out.println();
    }

    static void otherThread(String base) throws Exception {
        System.out.println("== 5. Pitfall: the proxy on another thread ==");
        Events.clear();
        String body = get(HttpClient.newHttpClient(), base + "/login/async?user=carol");
        awaitEvent("@PreDestroy");
        System.out.println("GET /login/async?user=carol");
        Events.drain().forEach(e -> System.out.println("  " + e));
        System.out.println("  response: " + body);
    }

    // ---- helpers ------------------------------------------------------------------------------

    private static String get(HttpClient http, String url) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString()).body();
    }

    /** @PreDestroy runs in FrameworkServlet's finally block, which can finish after the client has the response. */
    private static void awaitEvent(String prefix) throws InterruptedException {
        for (int i = 0; i < 200 && Events.count(prefix) == 0; i++) {
            Thread.sleep(10);
        }
    }

    private static String shortName(String className) {
        return className == null ? "null" : className.substring(className.lastIndexOf('.') + 1);
    }
}

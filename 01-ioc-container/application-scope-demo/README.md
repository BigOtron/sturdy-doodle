# Application scope: one bean per ServletContext, stored where any code can see it

An **application-scoped** bean exists once per `ServletContext`, the one object a servlet container
keeps for the whole web application. It sounds like a singleton, and in a one-context Boot app it
mostly behaves like one, but it is built differently: the instance is stored as a **`ServletContext`
attribute** instead of in the bean factory's singleton cache, it is created **on the first call
through its proxy** instead of during refresh, and its lifecycle belongs to the servlet container
instead of the `ApplicationContext`. This module runs a small Spring Boot web app on a real embedded
Tomcat, reads the `ServletContext` directly, attaches a second Spring context to the same
`ServletContext`, and closes everything to see which `@PreDestroy` callbacks run. Every claim is also
a test.

It shows:

- **lazy creation**: after startup the singleton `AppStats` exists and `AppPreferences` does not; the
  first proxy call creates it and stores the raw target as attribute **`scopedTarget.appPreferences`**;
- **one instance for every request, session and client**, and **no `HttpSession`** created;
- a **plain `HttpServlet`** (not a Spring bean) reading the same object with `getAttribute`;
- a **`@Scheduled` job** using it with no request bound, while a `@SessionScope` bean on the same
  thread throws `ScopeNotActiveException`;
- **two Spring contexts on one `ServletContext`** sharing the instance by **bean name**, the first
  context to create it supplying the definition, while each context gets its own singleton;
- the traps: **embedded Boot never runs `@PreDestroy` on application-scoped beans**, the **creation
  race** in `ServletContextScope.get` (no lock), code outside Spring **removing the attribute**, a
  second context **overwriting the scope attribute** that `ContextCleanupListener` relies on, and a
  different bean name silently meaning a different instance.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. Like its siblings [request-scope-demo](../request-scope-demo) and
[session-scope-demo](../session-scope-demo), this module adds Spring Boot **4.2.0**, the Boot line
built on Framework 7.1.0, through the BOM (no Boot Gradle plugin). In [build.gradle.kts](build.gradle.kts):

| Dependency | Why |
|---|---|
| `platform("org.springframework.boot:spring-boot-dependencies:4.2.0")` | The BOM. Aligns every Boot module, Tomcat 11, Jackson and the test libraries. |
| `spring-boot-starter-webmvc` | Spring MVC, embedded Tomcat (the owner of the real `ServletContext`), Jackson, and `jakarta.annotation-api` for `@PostConstruct` / `@PreDestroy`. |
| `spring-boot-starter-webmvc-test` (test) | `spring-test` (MockMvc, `MockServletContext`), `@SpringBootTest`, `@AutoConfigureMockMvc`. |

Without the Boot plugin there is no `-parameters` flag, so `@RequestParam("value")` names its
parameter explicitly (see the request-scope README).

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: starts the Boot app on a random port, drives it with two `HttpClient`s (`alice`, `bob`), reads the `ServletContext`, builds a second context, closes both and prints which callbacks ran. |
| [ApplicationScopeApplication](src/main/java/dev/shermuhammad/ioc/web/ApplicationScopeApplication.java) | `@SpringBootApplication @EnableScheduling`. |
| [AppPreferences](src/main/java/dev/shermuhammad/ioc/web/beans/AppPreferences.java) | `@Component @ApplicationScope`. Records `new` / `@PostConstruct` / `@PreDestroy`, holds a `theme`, and remembers which context created it (`demo.context-name`). Its `@PostConstruct` sleeps 50 ms to stand in for a slow init. |
| [AppStats](src/main/java/dev/shermuhammad/ioc/web/beans/AppStats.java) | A plain singleton with the same logging: the contrast. |
| [PreferencesService](src/main/java/dev/shermuhammad/ioc/web/beans/PreferencesService.java) | A singleton `@Service` injecting `AppPreferences` (its proxy). |
| [SessionNote](src/main/java/dev/shermuhammad/ioc/web/beans/SessionNote.java) | A `@SessionScope` bean, for the background-thread contrast. |
| [NightlyJob](src/main/java/dev/shermuhammad/ioc/web/beans/NightlyJob.java) | `@Scheduled` (initial delay `demo.job.initial-delay`, then hourly): calls both proxies and records the result or the exception. |
| [PreferencesController](src/main/java/dev/shermuhammad/ioc/web/PreferencesController.java) | `/ping` (touches nothing), `/prefs`, `/prefs/theme?value=`. |
| [LegacyServlet](src/main/java/dev/shermuhammad/ioc/web/LegacyServlet.java) | A plain `HttpServlet` at `/legacy`, created with `new`, that reads `getServletContext().getAttribute("scopedTarget.appPreferences")`. |
| [WebConfig](src/main/java/dev/shermuhammad/ioc/web/WebConfig.java) | Registers `LegacyServlet` with a `ServletRegistrationBean`. |
| [CleanupListenerConfig](src/main/java/dev/shermuhammad/ioc/web/CleanupListenerConfig.java) | Off by default. With `demo.cleanup-listener=true` it registers Spring's `ContextCleanupListener` with Tomcat. |
| [SecondContext](src/main/java/dev/shermuhammad/ioc/web/SecondContext.java) | Builds a child `AnnotationConfigWebApplicationContext` on the same `ServletContext`, as a second `DispatcherServlet` would, with `demo.context-name=child`. |
| [Events](src/main/java/dev/shermuhammad/ioc/support/Events.java), [Ids](src/main/java/dev/shermuhammad/ioc/support/Ids.java) | Callbacks record into a list (they run on Tomcat and scheduler threads), and instance numbering. |
| [ApplicationScopeWebTest](src/test/java/dev/shermuhammad/ioc/ApplicationScopeWebTest.java) | 10 `@SpringBootTest` + MockMvc tests: same instance for every session, no session created, the attribute name, the scope attribute, the meta-annotation, the two bean definitions, a plain thread vs. a session bean, removing the attribute, and the creation race. |
| [RealTomcatTest](src/test/java/dev/shermuhammad/ioc/RealTomcatTest.java) | 9 tests, each on its own embedded Tomcat: laziness, the legacy servlet, `@Scheduled`, no `@PreDestroy` in embedded Boot, `ContextCleanupListener` restoring it, the overwritten scope attribute, the dropped callback, two contexts sharing (first creator wins), and sharing by bean name. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:application-scope-demo:run
./gradlew :01-ioc-container:application-scope-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 / Spring Boot 4.2.0. Tomcat
thread numbers change from run to run:

```

== 1. After startup: the singleton exists, the application-scoped bean does not ==
    new AppStats#1                         on main
  AppStats created during startup                      = 1
  AppPreferences created during startup                = 0
  'appPreferences'               scope=singleton   class=ScopedProxyFactoryBean
  'scopedTarget.appPreferences'  scope=application class=AppPreferences
  getBean("appPreferences").getClass()                 = AppPreferences$$SpringCGLIB$$0
  AopUtils.isCglibProxy(..)                            = true
  sc.getAttribute("scopedTarget.appPreferences")       = null
  sc.getAttribute(ServletContextScope.class.getName()) = ServletContextScope
  ... same object as getRegisteredScope("application") = true

== 2. The first call through the proxy creates it, and stores it in the ServletContext ==
alice: GET /ping
    response: pong
alice: GET /prefs
    new AppPreferences#1 by 'root'         on http-nio-auto-1-exec-2
    @PostConstruct AppPreferences#1        on http-nio-auto-1-exec-2
    response: {"controllerSees":"AppPreferences#1 theme=light","serviceSees":"AppPreferences#1 theme=light","session":"none"}
  sc.getAttribute("scopedTarget.appPreferences")       = AppPreferences#1 theme=light
  ... is a proxy?                                      = false

== 3. One instance for every request, session and client ==
alice: GET /prefs/theme?value=dark
    response: AppPreferences#1 theme=dark
bob: GET /prefs
    response: {"controllerSees":"AppPreferences#1 theme=dark","serviceSees":"AppPreferences#1 theme=dark","session":"none"}
AppPreferences created so far = 1

== 4. A plain HttpServlet (not a Spring bean) reads it from the ServletContext ==
bob: GET /legacy
    response: servletContext.getAttribute("scopedTarget.appPreferences") = AppPreferences#1 theme=dark

== 5. No HTTP request needed: main thread and a @Scheduled job ==
  [main] proxy.describe()                              = AppPreferences#1 theme=dark
    job: application bean -> AppPreferences#1 theme=dark on scheduling-1
    job: session bean     -> ScopeNotActiveException on scheduling-1

== 6. A second Spring context on the same ServletContext (like a 2nd DispatcherServlet) ==
    new AppStats#2                         on main
  child defines its own 'appPreferences'?              = true
  root  proxy -> target                                = AppPreferences#1 theme=dark, created by 'root'
  child proxy -> target                                = AppPreferences#1 theme=dark, created by 'root'
  same proxy object?                                   = false
  singleton AppStats: root / child                     = AppStats#1 / AppStats#2
  ServletContextScope attribute still root's?          = false

== 7. Non-Spring code removes the attribute: a new instance, no @PreDestroy ==
sc.removeAttribute("scopedTarget.appPreferences")
alice: GET /prefs
    new AppPreferences#2 by 'root'         on http-nio-auto-1-exec-6
    @PostConstruct AppPreferences#2        on http-nio-auto-1-exec-6
    response: {"controllerSees":"AppPreferences#2 theme=light","serviceSees":"AppPreferences#2 theme=light","session":"none"}

== 8. Shutdown: who runs @PreDestroy? ==
child.close()
    @PreDestroy AppStats#2                 on main
root.close()   (Boot stops the embedded Tomcat, destroying the ServletContext)
    @PreDestroy AppStats#1                 on main
  sc.getAttribute("scopedTarget.appPreferences") after close = null
  @PreDestroy calls on AppPreferences                  = 0 (instances #1 and #2 were created)
```

The rest of this README explains every line.

---

## 1. After startup: the singleton exists, the application-scoped bean does not

```java
@Component
@ApplicationScope
public class AppPreferences { ... }
```

`@ApplicationScope` is a composed annotation: it is meta-annotated with
`@Scope(WebApplicationContext.SCOPE_APPLICATION)` and declares `proxyMode() default
ScopedProxyMode.TARGET_CLASS`, so it means `@Scope(scopeName = "application", proxyMode =
TARGET_CLASS)` (`applicationScopeIsShorthandForScopeApplicationWithATargetClassProxy`). As with every
scoped proxy, component scanning then registers **two** bean definitions:

```
'appPreferences'               scope=singleton   class=ScopedProxyFactoryBean
'scopedTarget.appPreferences'  scope=application class=AppPreferences
```

- `appPreferences` is a **singleton** `ScopedProxyFactoryBean`. It produces the CGLIB subclass
  `AppPreferences$$SpringCGLIB$$0`, which is what `PreferencesController`, `PreferencesService` and
  `NightlyJob` receive. Every method call on it does `beanFactory.getBean("scopedTarget.appPreferences")`.
- `scopedTarget.appPreferences` is the real class with scope `"application"`, and
  `autowireCandidate=false`, so injection by type always lands on the proxy.

`getBean("scopedTarget.appPreferences")` goes through `AbstractBeanFactory.doGetBean`. For any scope
that is not singleton or prototype it looks the name up in the registered scopes and calls
`scope.get(beanName, objectFactory)`. For `"application"` that scope is a **`ServletContextScope`**.

### Who registers `ServletContextScope`

There are two paths, and which one runs depends on the kind of context:

| Context | Where the `application` scope is registered |
|---|---|
| Classic WAR (`XmlWebApplicationContext`, `AnnotationConfigWebApplicationContext`) and `GenericWebApplicationContext` (also what `@SpringBootTest` uses in its default MOCK environment) | `postProcessBeanFactory` calls `WebApplicationContextUtils.registerWebApplicationScopes(beanFactory, servletContext)`, which registers `request`, `session` and, because a `ServletContext` is present, `application`. |
| Embedded Boot (`ServletWebServerApplicationContext`) | `postProcessBeanFactory` calls the **one-argument** `registerWebApplicationScopes(beanFactory)`, which has no `ServletContext` yet and so registers only `request` and `session`. `application` is registered later, in `onRefresh`, when Tomcat starts and calls Boot's `WebApplicationContextInitializer`, whose `registerApplicationScope` does the same two lines as the Framework method. |

Either way, the last three lines of section 1 show the result:

```
sc.getAttribute("scopedTarget.appPreferences")       = null
sc.getAttribute(ServletContextScope.class.getName()) = ServletContextScope
... same object as getRegisteredScope("application") = true
```

Besides registering it with the bean factory, both paths store the scope object itself as the
`ServletContext` attribute `org.springframework.web.context.support.ServletContextScope`. The source
comment says why: *"for ContextCleanupListener to detect it"*. It is **not** how two contexts share
beans (section 6), and it causes a trap there.

And the bean itself is nowhere yet: `AppStats#1` was constructed during refresh, because
`preInstantiateSingletons` creates every non-lazy singleton, but `AppPreferences` was not. Only the
proxy (a singleton) was created, and creating a proxy does not touch the target
(`createdOnTheFirstProxyCallNotDuringRefresh`).

## 2. The first call through the proxy creates it

```
alice: GET /ping
    response: pong
alice: GET /prefs
    new AppPreferences#1 by 'root'         on http-nio-auto-1-exec-2
    @PostConstruct AppPreferences#1        on http-nio-auto-1-exec-2
```

`/ping` doesn't use the bean, so nothing happens. `/prefs` calls `preferences.describe()` on the
proxy, which calls `getBean("scopedTarget.appPreferences")`, which calls `ServletContextScope.get`.
This is the whole method in 7.1.0:

```java
public Object get(String name, ObjectFactory<?> objectFactory) {
    Object scopedObject = this.servletContext.getAttribute(name);
    if (scopedObject == null) {
        scopedObject = objectFactory.getObject();      // createBean: constructor, injection, @PostConstruct
        this.servletContext.setAttribute(name, scopedObject);
    }
    return scopedObject;
}
```

So the storage is literally `ServletContext.setAttribute(beanName, target)`, with the **target** bean
name as the key:

```
sc.getAttribute("scopedTarget.appPreferences")       = AppPreferences#1 theme=light
... is a proxy?                                      = false
```

The attribute holds the raw object, not the proxy, and nothing is stored under `appPreferences`
(`theRawTargetIsAServletContextAttributeNamedAfterTheTargetBean`). Note what is missing compared with
the [session-scope demo](../session-scope-demo): no `synchronized`, no mutex, no write-back at the end
of the request. Section "The creation race" below shows what the missing lock costs.

While creating the bean, `AbstractBeanFactory` also calls `scope.registerDestructionCallback(name,
...)` because the bean has a `@PreDestroy` method. `ServletContextScope` keeps those callbacks in a
plain `LinkedHashMap` inside the scope object, keyed by bean name, and runs them only from its
`destroy()` method. Section 8 is about who calls that.

## 3. One instance for every request, session and client

```
alice: GET /prefs/theme?value=dark
    response: AppPreferences#1 theme=dark
bob: GET /prefs
    response: {"controllerSees":"AppPreferences#1 theme=dark", ... ,"session":"none"}
AppPreferences created so far = 1
```

Alice's change is visible to Bob: there is one `ServletContext`, so there is one attribute, so there
is one object. The controller and the service see the same target through their separate injection
points. `"session":"none"` shows that, unlike a session-scoped bean, using it never creates an
`HttpSession` (`usingItDoesNotCreateAnHttpSession`). The MockMvc test does the same with two
`MockHttpSession`s (`everySessionAndRequestSeesTheSameInstance`).

Because every request thread shares this one object, it needs exactly the thread-safety a singleton
needs. That's why `theme` is `volatile`.

## 4. Non-Spring code can read it

```
bob: GET /legacy
    response: servletContext.getAttribute("scopedTarget.appPreferences") = AppPreferences#1 theme=dark
```

[LegacyServlet](src/main/java/dev/shermuhammad/ioc/web/LegacyServlet.java) is created with `new` and
registered with a `ServletRegistrationBean`. It has no injection and never looks up an
`ApplicationContext`; it reads a servlet attribute, as a JSP (`${applicationScope['scopedTarget.appPreferences']}`),
a filter or a third-party servlet could. This is the one feature a singleton cannot offer, and the
reason the scope exists. The catch is that the key is the **target** bean name with the
`scopedTarget.` prefix, an implementation detail that changes if the bean is renamed or loses its
proxy. Before the first proxy call the servlet sees `null` (`aPlainServletReadsTheTargetFromTheServletContext`):
laziness leaks into non-Spring code too.

Access works in both directions, which section 7 turns into a trap.

## 5. No HTTP request needed (check question 2)

```
  [main] proxy.describe()                              = AppPreferences#1 theme=dark
    job: application bean -> AppPreferences#1 theme=dark on scheduling-1
    job: session bean     -> ScopeNotActiveException on scheduling-1
```

The `main` thread and the `scheduling-1` thread have no HTTP request, and the application-scoped
proxy works on both. A `@SessionScope` proxy called on the same scheduler thread fails.

The difference is in **where each scope finds its storage**:

| | `ServletContextScope` (`application`) | `SessionScope` / `RequestScope` |
|---|---|---|
| Storage | the `ServletContext` passed to its constructor at registration, held in a field | `RequestContextHolder.currentRequestAttributes()`, a **`ThreadLocal`** set by `RequestContextFilter` / `FrameworkServlet` for the duration of a request |
| On a thread with no request | works: the field is always there | `currentRequestAttributes()` throws `IllegalStateException: No thread-bound request found...`, which `AbstractBeanFactory` wraps in `ScopeNotActiveException: Scope 'session' is not active for the current thread` |

So the question "which session?" has no answer on a scheduler thread, while "which `ServletContext`?"
was answered once, at startup (`aSessionScopedBeanFailsOnTheSameKindOfThread`,
`worksOnAThreadWithNoBoundRequest`, `aScheduledJobCanUseItButNotASessionScopedBean`).

One edge: the scope only exists once a `ServletContext` does. In embedded Boot that is from `onRefresh`
on, so a `BeanFactoryPostProcessor` that calls the proxy would hit `No Scope registered for scope name
'application'`. Normal singletons, `@PostConstruct` methods, `ApplicationRunner`s and `@Scheduled`
jobs all run later and are fine.

## 6. Two Spring contexts on one `ServletContext`

A classic Spring MVC app has a root context (`ContextLoaderListener`) plus one child context per
`DispatcherServlet`. [SecondContext](src/main/java/dev/shermuhammad/ioc/web/SecondContext.java)
builds such a child on Boot's `ServletContext` and registers **its own** definitions of both classes
under the same bean names, so neither bean is inherited from the parent:

```
    new AppStats#2                         on main
  child defines its own 'appPreferences'?              = true
  root  proxy -> target                                = AppPreferences#1 theme=dark, created by 'root'
  child proxy -> target                                = AppPreferences#1 theme=dark, created by 'root'
  same proxy object?                                   = false
  singleton AppStats: root / child                     = AppStats#1 / AppStats#2
  ServletContextScope attribute still root's?          = false
```

- **Singletons are per context.** The child's refresh built `AppStats#2`; each bean factory has its own
  singleton cache.
- **Application-scoped beans are per `ServletContext`.** The child has its own proxy (`same proxy
  object? = false`) and its own `ServletContextScope` instance, but that scope reads the same
  `ServletContext`, finds `scopedTarget.appPreferences` already there and returns `AppPreferences#1`.
  The child's definition (with `demo.context-name=child`) is never used. If the child had touched it
  first, the child's definition would have created it and the root would get an instance "created by
  'child'" (`twoContextsShareTheInstanceAndTheFirstToCreateItWins`).
- **Sharing is by attribute name, which is the bean name.** Nothing links the two definitions except
  the string `scopedTarget.appPreferences`. Import the same class with `@Import(AppPreferences.class)`
  and the bean is named after its fully qualified class name, so the target is stored under
  `scopedTarget.dev.shermuhammad.ioc.web.beans.AppPreferences` and the child gets a **second**
  instance (`sharingIsByBeanNameSoADifferentNameMeansADifferentInstance`). Conversely, two unrelated
  beans that happen to share a name in different contexts would hand each other objects of the wrong
  type.
- **The scope attribute was overwritten.** The child's refresh called
  `registerWebApplicationScopes(beanFactory, sc)`, which did `sc.setAttribute(ServletContextScope.class.getName(), childScope)`.
  Only one scope object can sit under that key, and it is now the child's. Section 8 shows why that
  matters.

## 7. Non-Spring code removes the attribute

```
sc.removeAttribute("scopedTarget.appPreferences")
alice: GET /prefs
    new AppPreferences#2 by 'root'         on http-nio-auto-1-exec-6
    @PostConstruct AppPreferences#2        on http-nio-auto-1-exec-6
```

`ServletContextScope` keeps no reference to the instance; the `ServletContext` is the only storage. So
when any code removes (or replaces) the attribute, the next proxy call finds `null` and silently
creates `AppPreferences#2`, losing the `dark` theme. No `@PreDestroy` runs for `#1`, because Spring was
not told (`removingTheAttributeByHandSilentlyCreatesANewInstance`). Spring's own
`ServletContextScope.remove(name)` (reachable via `ConfigurableBeanFactory.destroyScopedBean`) removes
the callback and the attribute together, but it doesn't run the callback either.

Worse, `#2` registers its destruction callback under the same name, which **replaces** `#1`'s callback
in the scope's map. `#1` can now never be destroyed, even with a cleanup listener
(`removingTheAttributeDropsTheOldDestructionCallback`). Session scope behaves better here, because
there each callback is its own session attribute that the container unbinds.

## 8. Shutdown: who runs `@PreDestroy`?

```
child.close()
    @PreDestroy AppStats#2                 on main
root.close()   (Boot stops the embedded Tomcat, destroying the ServletContext)
    @PreDestroy AppStats#1                 on main
  sc.getAttribute("scopedTarget.appPreferences") after close = null
  @PreDestroy calls on AppPreferences                  = 0 (instances #1 and #2 were created)
```

Both singletons were destroyed by their contexts. **Neither application-scoped instance was**, and
Tomcat has dropped the attributes, so they are simply garbage.

The reason is that `context.close()` destroys singletons (`destroySingletons`) and nothing else: a
bean factory never calls `destroy()` on its registered scopes. `ServletContextScope implements
DisposableBean`, but it is not a bean; its `destroy()` is meant to be called by the servlet
container's shutdown, through **`ContextCleanupListener`**:

```java
// ContextCleanupListener.contextDestroyed -> cleanupAttributes(servletContext)
for each attribute name starting with "org.springframework.":
    if (value instanceof DisposableBean db) db.destroy();
```

That is why the scope stores itself under `org.springframework.web.context.support.ServletContextScope`:
the listener finds it there and calls `destroy()`, which runs every registered callback.

| Deployment | Is `ContextCleanupListener` registered? | `@PreDestroy` on application-scoped beans |
|---|---|---|
| Classic WAR with `ContextLoaderListener` | Yes: `ContextLoaderListener.contextDestroyed` closes the root context and then calls `ContextCleanupListener.cleanupAttributes` | Runs when the web app is undeployed |
| Embedded Boot (this module) | No: Boot does not use `ContextLoaderListener` | **Never runs** (`embeddedBootNeverRunsPreDestroyOnApplicationScopedBeans`) |
| Embedded Boot + `demo.cleanup-listener=true` | Yes, via [CleanupListenerConfig](src/main/java/dev/shermuhammad/ioc/web/CleanupListenerConfig.java) | Runs when Tomcat stops during `close()` (`registeringContextCleanupListenerRestoresPreDestroy`) |

Even with the listener, only **one** scope object is found, the one stored last. After section 6 that
is the child's scope, whose map is empty, so `AppPreferences#1`'s callback in the root's scope is never
run (`aSecondContextOverwritesTheScopeAttributeSoTheCleanupListenerMissesRootBeans`). The same applies
to a classic root context plus a `DispatcherServlet`: beans created through the root's scope miss
`@PreDestroy` at undeploy. This is my reading of the code, confirmed by the test for the embedded case;
I haven't run it on a standalone Tomcat.

**Practical rule:** don't rely on `@PreDestroy` for an application-scoped bean. If it holds a
resource, make the resource a singleton bean (destroyed by the context) and have the
application-scoped bean reference it, or register `ContextCleanupListener` yourself and keep to one
context.

---

## The creation race

`ServletContextScope.get` is check-then-act with no lock, and `AbstractBeanFactory` adds none for
custom scopes (it only tracks "currently in creation" in a `ThreadLocal`, as for prototypes). So two
threads that make the first call at the same time can both see `null`, both create an instance, and
both `setAttribute`; the last write wins, and the other instance lives on only inside whichever
request created it. Compare:

| Scope | First-access locking |
|---|---|
| singleton | `DefaultSingletonBeanRegistry` locks around creation: exactly one instance |
| session | `SessionScope.get` synchronizes on the session mutex: exactly one per session |
| application | **none** |

`concurrentFirstAccessCanCreateMoreThanOneInstance` removes the attribute, releases 8 threads at
once through a `CyclicBarrier`, and checks that more than one label came back. The 50 ms
`@PostConstruct` widens the window; with it the duplicate showed up in every test run. A faster init
makes the window smaller, not zero. In practice the first call usually happens in a warm-up or the first
request, but a burst of traffic right after startup can hit it. Cheap fixes: touch the bean once at
startup (an `ApplicationRunner` calling any method on the proxy), or make creation idempotent.

## Check questions

**1. Two observable differences between `@ApplicationScope` and a plain singleton in a one-context Boot
app.** Any two of these, each visible in the output:

- **When it's created:** the singleton during refresh (`AppStats#1` in section 1), the
  application-scoped bean on the first proxy call (section 2).
- **Where it's stored:** the singleton in the bean factory's singleton cache, invisible outside Spring;
  the application-scoped target as `ServletContext` attribute `scopedTarget.appPreferences`, readable
  (and removable) by a plain servlet (sections 4 and 7).
- **What gets injected:** the singleton itself vs. a CGLIB proxy (`getClass()` is
  `AppPreferences$$SpringCGLIB$$0`, `final` methods bypass it, and every call does a `getBean`).
- **Destruction:** the singleton's `@PreDestroy` runs on `close()`; the application-scoped bean's
  doesn't in embedded Boot (section 8).
- **Creation locking:** exactly one singleton, possibly several application-scoped instances under a
  concurrent first access (previous section).

**2. Why can `@Scheduled` use an `@ApplicationScope` bean but not a `@SessionScope` one?** See
section 5: `ServletContextScope` holds its `ServletContext` in a field, set once at startup, so it
needs nothing from the calling thread. `SessionScope` finds the session through
`RequestContextHolder`'s `ThreadLocal`, which only request-handling threads have; on the scheduler
thread it throws `IllegalStateException`, wrapped in `ScopeNotActiveException`.

## Summary

| Question | Application scope (`@ApplicationScope`) | Singleton |
|---|---|---|
| How many | one per `ServletContext`, shared by every context on it **with the same bean name** | one per bean factory |
| Stored in | `ServletContext` attribute `scopedTarget.<name>` | `DefaultSingletonBeanRegistry` |
| Created | first call through the proxy | refresh (unless `@Lazy`) |
| First-access lock | none | yes |
| Injected as | singleton CGLIB proxy | the bean |
| Needs a request on the thread | no | no |
| Visible to non-Spring code | yes, via `getAttribute` | no |
| `@PreDestroy` | only if `ContextCleanupListener` runs and finds the creating context's scope; never in plain embedded Boot | on `context.close()` |
| Available | web contexts only, and only once a `ServletContext` exists | everywhere |

## Corrections to the lesson's claims

- **"One instance per `ServletContext`, stored as an attribute; with the proxy the key is
  `scopedTarget.appPreferences`."** Confirmed. The key is the **target** bean name; nothing is stored
  under `appPreferences`, and the stored object is the raw target, not the proxy.
- **"`@ApplicationScope` = `@Scope("application", proxyMode = TARGET_CLASS)`."** Confirmed.
- **"`ServletContextScope` is registered by `WebApplicationContextUtils.registerWebApplicationScopes`."**
  True for classic contexts and for `@SpringBootTest`'s MOCK environment, **not for embedded Boot**:
  there Boot's `WebApplicationContextInitializer.registerApplicationScope` registers it in `onRefresh`,
  after the one-argument `registerWebApplicationScopes` has registered only request and session.
- **"The scope itself is also stored in the `ServletContext` so multiple Spring contexts in one web app
  share it."** Half wrong. It is stored there, but **for `ContextCleanupListener`**, as the source
  comment says, and it is **not shared**: every context creates its own `ServletContextScope` and
  overwrites the attribute (section 6). The contexts share the *beans* only because every scope
  instance reads the same `ServletContext` attributes.
- **"Two contexts on the same `ServletContext` share the same instance; first definition to create
  wins."** Confirmed, with the precision that it only works when both definitions have the **same
  bean name**. The other definition's settings (here `demo.context-name`) are ignored.
- **"Works without a thread-bound request."** Confirmed (`main`, a plain thread, `@Scheduled`), as
  long as the scope has been registered, which in embedded Boot means from `onRefresh` on.
- **"Created lazily on first proxy call, not at refresh."** Confirmed. Add that creation is
  **unsynchronized**, so concurrent first calls can create several instances.
- **"Destruction via `ContextCleanupListener` in classic deployments; unsure about embedded Boot."**
  Answer: **in embedded Boot, `@PreDestroy` on application-scoped beans never runs**. Boot does not
  register `ContextCleanupListener`, and `close()` never destroys scopes. Registering the listener
  yourself restores it, but the listener only sees the scope stored last, so with several contexts
  some callbacks are still lost, and an attribute removed or replaced by hand drops its callback.
- **"Visible to non-Spring code via `servletContext.getAttribute`."** Confirmed, and it is writable
  too: removing the attribute makes Spring silently create a new instance.

## Pitfalls (beyond the docs)

- **It isn't a "better singleton".** In a one-context Boot app, application scope only adds a proxy,
  laziness, a creation race and lost `@PreDestroy`. Use it when non-Spring code must read the object
  from the `ServletContext`, or when several contexts in one WAR must share state. Otherwise use a
  singleton.
- **Not in non-web contexts and not in WebFlux.** An `AnnotationConfigApplicationContext` or a Boot app
  with `spring.main.web-application-type=none` has no `application` scope, and startup fails with
  `No Scope registered for scope name 'application'` as soon as the target is needed. WebFlux has no
  `ServletContext`; use a singleton.
- **`MockMvc` tests use a `MockServletContext`.** It belongs to the test context, which the test
  framework caches and shares between test classes with the same configuration. State in an
  application-scoped bean therefore leaks between test classes exactly like a singleton's, and the
  laziness assertions only hold in a fresh context (that's why [RealTomcatTest](src/test/java/dev/shermuhammad/ioc/RealTomcatTest.java)
  starts its own app per test).
- **Distributed / clustered apps.** There is one `ServletContext` per JVM, so "application" means "this
  node". It is not shared across instances behind a load balancer.
- **Attribute names are public API by accident.** Any code doing `getAttribute("scopedTarget.x")` breaks
  when someone renames the bean, switches to `proxyMode = INTERFACES` (same prefix, but a different
  object type), or removes the proxy (`@Scope("application")` without proxy stores under `x`).
- **Hot redeploy leaks.** A bean that isn't destroyed and holds threads or connections keeps the old
  web app's class loader alive after a redeploy on a standalone container.

## Things to try

1. **Remove the proxy.** Replace `@ApplicationScope` with `@Scope("application")` on `AppPreferences`.
   Predict whether startup fails (it did for session scope) and, if not, when the bean is created and
   under which attribute name. Then explain the difference using section 5.
2. **Close the race.** Add an `ApplicationRunner` bean that calls `preferences.label()` once. Predict
   which section of the output changes, and whether
   `concurrentFirstAccessCanCreateMoreThanOneInstance` still passes (look at what the test does first).
3. **Restore `@PreDestroy`.** Run with `--args='--demo.cleanup-listener=true'` (or add the property in
   `App.main`). Predict how many `@PreDestroy AppPreferences` lines section 8 prints, and for which
   instance, given sections 6 and 7. Then comment out section 6 and predict again.
4. **Let the child win.** In `App`, move `secondContext(...)` before `firstCall(...)` and call
   `child.getBean(AppPreferences.class).label()` inside it. Predict the `created by` value that Alice
   sees in section 2.
5. **A non-web context.** Write a test that creates an `AnnotationConfigApplicationContext` with
   `AppPreferences` registered. Predict the exception and when it is thrown: at `refresh()` or at the
   first proxy call.

## References

- [Bean Scopes: Application Scope](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-application)
- [Scoped Beans as Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other-injection)
- [`@ApplicationScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/annotation/ApplicationScope.html)
- [`ServletContextScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/support/ServletContextScope.html)
- [`WebApplicationContextUtils#registerWebApplicationScopes` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/support/WebApplicationContextUtils.html)
- [`ContextCleanupListener` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/ContextCleanupListener.html)
- [`ScopeNotActiveException` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/ScopeNotActiveException.html)
- [Spring Boot: Servlet Context Initialization](https://docs.spring.io/spring-boot/reference/web/servlet.html#web.servlet.embedded-container.context-initializer)
- Sibling modules: [request-scope-demo](../request-scope-demo/README.md), [session-scope-demo](../session-scope-demo/README.md), [singleton-scope-demo](../singleton-scope-demo/README.md)

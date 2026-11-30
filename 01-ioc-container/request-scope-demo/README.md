# Request scope: one bean per HTTP request, reached through a singleton proxy

A **request-scoped** bean lives exactly as long as one HTTP request: the first use inside a request
creates it, every other use in the same request gets that same object, and `@PreDestroy` runs when
the request completes. A singleton controller can still inject it, because what it really gets is a
**singleton CGLIB proxy** that looks the current target up on every call. This module runs a small
Spring Boot web app on a real embedded Tomcat, sends it real HTTP requests, prints every lifecycle
callback with the thread it ran on, and backs each claim with a MockMvc test. It starts one step
earlier, with plain `AnnotationConfigApplicationContext`s, to show that the `request` scope is not
built into the container at all: a web-aware context has to register it.

It shows:

- **web scopes need a web-aware context**: in a plain context a `@Scope("request")` bean starts fine
  but `getBean` throws `No Scope registered for scope name 'request'`, and what
  **`WebApplicationContextUtils.registerWebApplicationScopes`** adds;
- **one instance per request**, shared by the controller and a service, a new one on the next request,
  and **`@PreDestroy` at the end of the request** on the request thread;
- what is really injected: **two bean definitions**, a singleton `ScopedProxyFactoryBean` named
  `loginAction` and the request-scoped `scopedTarget.loginAction`, and the target stored as an
  **`HttpServletRequest` attribute**;
- the traps: the proxy used **on another thread**, a **plain `@Scope("request\")` injected into a
  singleton**, **final methods** that bypass the proxy, and a **`@SpringBootTest` thread that
  already has a mock request bound**.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. This module adds Spring Boot **4.2.0**, the Boot line built on
Framework 7.1.0 (its `spring-boot-dependencies` BOM pins `spring-framework.version` to `7.1.0`;
Boot 4.1.x is still on Framework 7.0.x). In [build.gradle.kts](build.gradle.kts):

| Dependency | Why |
|---|---|
| `platform("org.springframework.boot:spring-boot-dependencies:4.2.0")` | The BOM. Aligns every Boot module, Tomcat 11, Jackson and the test libraries. It also lifts the shared `junit-jupiter:5.11.4` from `buildSrc` to **6.1.3** in this module, because Boot 4.2 is built against JUnit 6. |
| `spring-boot-starter-webmvc` | Spring MVC, embedded Tomcat, Jackson, and `jakarta.annotation-api` for `@PostConstruct` / `@PreDestroy`. In Boot 4 the old `spring-boot-starter-web` is split into technology-specific starters; this is the MVC one. |
| `spring-boot-starter-webmvc-test` (test) | `spring-test` (MockMvc, `MockHttpServletRequest`), `@SpringBootTest`, and `@AutoConfigureMockMvc`, which moved to `org.springframework.boot.webmvc.test.autoconfigure` in Boot 4. |

The module uses the BOM, not the Spring Boot Gradle plugin, so it stays a plain `application` like its
siblings. One consequence is in [Pitfalls](#pitfalls-beyond-the-docs): no `-parameters` flag.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: plain contexts first (sections 1–2), then starts the Boot app on a random port and calls it with `java.net.http.HttpClient` (sections 3–5). |
| [RequestScopeApplication](src/main/java/dev/shermuhammad/ioc/web/RequestScopeApplication.java) | `@SpringBootApplication`. It lives in `ioc.web`, so component scanning does not pick up the plain-context configs in `ioc.plain`. |
| [LoginAction](src/main/java/dev/shermuhammad/ioc/web/beans/LoginAction.java) | The docs' example: `@Component @RequestScope`, holds a `user`, records `new` / `@PostConstruct` / `@PreDestroy`, and has one `final` getter. |
| [GreetingService](src/main/java/dev/shermuhammad/ioc/web/beans/GreetingService.java) | A singleton `@Service` that injects `LoginAction` and reads it back. |
| [LoginController](src/main/java/dev/shermuhammad/ioc/web/LoginController.java) | `GET /login` sets the user through the proxy and reports what the controller, the service and the request attribute see; `GET /login/async` reads the proxy from a `CompletableFuture`. |
| [Visit](src/main/java/dev/shermuhammad/ioc/plain/Visit.java), [VisitLogger](src/main/java/dev/shermuhammad/ioc/plain/VisitLogger.java) | A request-scoped bean and a singleton that depends on it, for the plain contexts. |
| [VisitConfig](src/main/java/dev/shermuhammad/ioc/plain/VisitConfig.java), [EagerVisitLoggerConfig](src/main/java/dev/shermuhammad/ioc/plain/EagerVisitLoggerConfig.java), [ProxiedVisitConfig](src/main/java/dev/shermuhammad/ioc/plain/ProxiedVisitConfig.java) | `@Scope("request")` alone; plus a singleton that injects it unproxied; the same with `proxyMode = TARGET_CLASS`. |
| [Events](src/main/java/dev/shermuhammad/ioc/support/Events.java), [Ids](src/main/java/dev/shermuhammad/ioc/support/Ids.java), [Failures](src/main/java/dev/shermuhammad/ioc/support/Failures.java) | Callbacks record into a list (they run on Tomcat threads, so printing would interleave), instance numbering, and short exception descriptions. |
| [logback.xml](src/main/resources/logback.xml) | Boot's console format at `WARN`, and silences the "cancelling refresh attempt" warning from the contexts `App` breaks on purpose. |
| [WebScopesNeedWebContextTest](src/test/java/dev/shermuhammad/ioc/WebScopesNeedWebContextTest.java) | 8 tests without Boot: no scope registered, `registerWebApplicationScopes`, binding a request by hand, `registerScope("request", new RequestScope())`, and what a real `WebApplicationContext` registers (no `websocket`). |
| [RequestScopeWebTest](src/test/java/dev/shermuhammad/ioc/RequestScopeWebTest.java) | 9 `@SpringBootTest` + MockMvc tests: one instance per request, `@PreDestroy` at request end, the request attribute, the two definitions, `@RequestScope`'s meta-annotation, `RequestContextFilter`, another thread, final methods, and the test-thread trap. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:request-scope-demo:run
./gradlew :01-ioc-container:request-scope-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 / Spring Boot 4.2.0 (the Tomcat
thread numbers can differ between runs):

```
== 1. Web scopes need a web-aware context ==
plain AnnotationConfigApplicationContext(VisitConfig):
  refresh()                          ok, Visits created = 0
  registeredScopeNames               = []
  getBeanDefinition(visit).scope     = request
  getBean(Visit.class)               -> IllegalStateException
     No Scope registered for scope name 'request'
plain context, a singleton injects the unproxied Visit:
  refresh()                          -> BeanCreationException
     root cause: IllegalStateException: No Scope registered for scope name 'request'
plain context, a singleton injects a scoped proxy:
  refresh()                          ok (the proxy is a singleton)
  visitLogger.current()              -> IllegalStateException
     No Scope registered for scope name 'request'

== 2. Registering the web scopes by hand ==
context + WebApplicationContextUtils.registerWebApplicationScopes(beanFactory):
  registeredScopeNames               = [request, session]  (no ServletContext -> no 'application')
  getBean(Visit.class) on main       -> ScopeNotActiveException: Error creating bean with name 'visit': Scope 'request' is not active for the current thread
     root cause: IllegalStateException: No thread-bound request found: Are you referring to request attributes outside of an actual web request, or processing a request outside of the originally receiving thread?
same, but a singleton injects the unproxied Visit:
  refresh()                          -> UnsatisfiedDependencyException
     contains: ScopeNotActiveException: Error creating bean with name 'visit': Scope 'request' is not active for the current thread
     root cause: IllegalStateException: No thread-bound request found: Are you referring to request attributes outside of an actual web request, or processing a request outside of the originally receiving thread?

== 3. One LoginAction per HTTP request (Boot, embedded Tomcat) ==
LoginActions created during startup = 0
GET /login?user=alice
  new LoginAction#1                      on http-nio-auto-1-exec-1
  @PostConstruct LoginAction#1           on http-nio-auto-1-exec-1
  @PreDestroy LoginAction#1 user=alice   on http-nio-auto-1-exec-1
  response: {"controllerSees":"LoginAction#1 user=alice","serviceSees":"LoginAction#1 user=alice","requestAttribute":"LoginAction#1","injectedClass":"LoginAction$$SpringCGLIB$$0","finalMethodViaProxy":"null"}
GET /login?user=bob
  new LoginAction#2                      on http-nio-auto-1-exec-2
  @PostConstruct LoginAction#2           on http-nio-auto-1-exec-2
  @PreDestroy LoginAction#2 user=bob     on http-nio-auto-1-exec-2
  response: {"controllerSees":"LoginAction#2 user=bob","serviceSees":"LoginAction#2 user=bob","requestAttribute":"LoginAction#2","injectedClass":"LoginAction$$SpringCGLIB$$0","finalMethodViaProxy":"null"}

== 4. What is really injected ==
  'loginAction'              scope=singleton class=ScopedProxyFactoryBean autowireCandidate=true
  'scopedTarget.loginAction' scope=request   class=LoginAction autowireCandidate=false
  getBean("loginAction").getClass()  = LoginAction$$SpringCGLIB$$0
  AopUtils.isCglibProxy(..)          = true
  same proxy every time?             = true
  getBeanNamesForType(LoginAction)   = [scopedTarget.loginAction, loginAction]
  registeredScopeNames               = [request, session, application]
  RequestContextFilter beans         = [requestContextFilter]

== 5. Pitfall: the proxy on another thread ==
GET /login/async?user=carol
  new LoginAction#3                      on http-nio-auto-1-exec-3
  @PostConstruct LoginAction#3           on http-nio-auto-1-exec-3
  @PreDestroy LoginAction#3 user=carol   on http-nio-auto-1-exec-3
  response: {"onRequestThread":"carol","onPoolThread":"ScopeNotActiveException: Error creating bean with name 'scopedTarget.loginAction': Scope 'request' is not active for the current thread","rootCause":"IllegalStateException: No thread-bound request found: Are you referring to request attributes outside of an actual web request, or processing a request outside of the originally receiving thread?"}
```

The rest of this README explains every line.

---

## 1. Web scopes need a web-aware context

```
plain AnnotationConfigApplicationContext(VisitConfig):
  refresh()                          ok, Visits created = 0
  registeredScopeNames               = []
  getBeanDefinition(visit).scope     = request
  getBean(Visit.class)               -> IllegalStateException
     No Scope registered for scope name 'request'
```

The container core knows only two scopes, and neither is a `Scope` object: **singleton** and
**prototype** are hard-coded branches in `AbstractBeanFactory.doGetBean` (see
[singleton-scope-demo](../singleton-scope-demo) and [prototype-scope-demo](../prototype-scope-demo)).
Every other scope name goes to a third branch that looks the name up in the factory's `scopes` map:

```java
// AbstractBeanFactory.doGetBean, spring-beans 7.1.0
String scopeName = mbd.getScope();
Scope scope = this.scopes.get(scopeName);
if (scope == null) {
    throw new IllegalStateException("No Scope registered for scope name '" + scopeName + "'");
}
try {
    Object scopedInstance = scope.get(beanName, () -> {
        beforePrototypeCreation(beanName);
        try {
            return createBean(beanName, mbd, args);
        }
        finally {
            afterPrototypeCreation(beanName);
        }
    });
    ...
}
catch (IllegalStateException ex) {
    throw new ScopeNotActiveException(beanName, scopeName, ex);
}
```

`@Scope("request")` is only a string in the bean definition. Nothing validates it at registration or
during `refresh()`, and `preInstantiateSingletons()` skips the definition because it is not a
singleton. So the context **starts** cleanly, `registeredScopeNames` is empty, and the failure waits
for the first `getBean`. Note the type: a plain `IllegalStateException`, thrown **before** the
`try`, so it is not wrapped in `ScopeNotActiveException`.

```
plain context, a singleton injects the unproxied Visit:
  refresh()                          -> BeanCreationException
     root cause: IllegalStateException: No Scope registered for scope name 'request'
plain context, a singleton injects a scoped proxy:
  refresh()                          ok (the proxy is a singleton)
  visitLogger.current()              -> IllegalStateException
     No Scope registered for scope name 'request'
```

"Starts fine" holds only while nobody resolves the bean during startup. A singleton that injects it
resolves it inside `refresh()`, and the startup fails. (The wrapper is `BeanCreationException`
"Unexpected exception during bean creation", because an `IllegalStateException` is not a
`BeansException`.) With a scoped proxy, the singleton gets the proxy, which is itself a singleton,
so startup succeeds again and the same exception moves to the first method call.

### Where the web scopes come from

Every web-aware `ApplicationContext` calls one static method from its `postProcessBeanFactory`
step (`AbstractRefreshableWebApplicationContext`, `GenericWebApplicationContext`, and Boot's
`ServletWebServerApplicationContext`):

```java
// WebApplicationContextUtils, spring-web 7.1.0
public static void registerWebApplicationScopes(ConfigurableListableBeanFactory beanFactory,
        @Nullable ServletContext sc) {
    beanFactory.registerScope(WebApplicationContext.SCOPE_REQUEST, new RequestScope());
    beanFactory.registerScope(WebApplicationContext.SCOPE_SESSION, new SessionScope());
    if (sc != null) {
        ServletContextScope appScope = new ServletContextScope(sc);
        beanFactory.registerScope(WebApplicationContext.SCOPE_APPLICATION, appScope);
        sc.setAttribute(ServletContextScope.class.getName(), appScope);
    }
    beanFactory.registerResolvableDependency(ServletRequest.class, new RequestObjectFactory());
    beanFactory.registerResolvableDependency(ServletResponse.class, new ResponseObjectFactory());
    beanFactory.registerResolvableDependency(HttpSession.class, new SessionObjectFactory());
    beanFactory.registerResolvableDependency(WebRequest.class, new WebRequestObjectFactory());
    ...
}
```

Besides the scopes, it makes `HttpServletRequest`, `HttpServletResponse`, `HttpSession` and
`WebRequest` injectable into singletons. Those are resolvable dependencies backed by an
`ObjectFactory`, and the container injects a JDK proxy that resolves the current request on each call:
the same idea as a scoped proxy, without a bean definition.

The **`websocket`** scope is not in that list. It is registered only by the STOMP message-broker
configuration, `@EnableWebSocketMessageBroker` (`WebSocketMessageBrokerConfigurationSupport`
declares a static `CustomScopeConfigurer` bean that adds `"websocket" -> new SimpSessionScope()`),
or the XML `<websocket:message-broker>` equivalent. Plain `@EnableWebSocket` does not register it.
`aWebApplicationContextRegistersRequestSessionAndApplicationButNotWebsocket` shows a real
`AnnotationConfigWebApplicationContext` with a `MockServletContext`: `[request, session,
application]`, and `No Scope registered for scope name 'websocket'`.

| Scope | Registered by | Context needed |
|---|---|---|
| `singleton`, `prototype` | built into `AbstractBeanFactory` | any |
| `request`, `session` | `registerWebApplicationScopes` | web-aware (or by hand) |
| `application` | same, only with a `ServletContext` | servlet web context |
| `websocket` | `@EnableWebSocketMessageBroker` (`SimpSessionScope`) | STOMP over WebSocket config |
| `thread` (`SimpleThreadScope`) | nobody: register it yourself | any |

## 2. Registering the web scopes by hand

```
context + WebApplicationContextUtils.registerWebApplicationScopes(beanFactory):
  registeredScopeNames               = [request, session]  (no ServletContext -> no 'application')
  getBean(Visit.class) on main       -> ScopeNotActiveException: Error creating bean with name 'visit': Scope 'request' is not active for the current thread
     root cause: IllegalStateException: No thread-bound request found: Are you referring to request attributes outside of an actual web request, or processing a request outside of the originally receiving thread?
```

`App` adds `WebApplicationContextUtils::registerWebApplicationScopes` as a
`BeanFactoryPostProcessor` (the one-argument overload passes `null` for the `ServletContext`). Now
the scope **exists**, but it is not **active**: `RequestScope.get` asks
`RequestContextHolder.currentRequestAttributes()`, the main thread has none, and that throws
`IllegalStateException("No thread-bound request found: ...")`. Because this one is thrown inside
`scope.get`, `doGetBean` wraps it in **`ScopeNotActiveException`** (a `BeanCreationException`).
Two different messages, two different meanings:

| Message | Meaning |
|---|---|
| `No Scope registered for scope name 'request'` | the context is not web-aware; nobody called `registerScope` |
| `Scope 'request' is not active for the current thread` | the scope exists, but this thread has no bound request |

```
same, but a singleton injects the unproxied Visit:
  refresh()                          -> UnsatisfiedDependencyException
     contains: ScopeNotActiveException: Error creating bean with name 'visit': Scope 'request' is not active for the current thread
     root cause: IllegalStateException: No thread-bound request found: ...
```

This is exactly what happens in a Boot web app when a controller injects a plain `@Scope("request")`
bean without a proxy: startup runs on the `main` thread, no request is bound, the singleton cannot be
built. The full `ScopeNotActiveException` message even suggests the fix: "...; consider defining a
scoped proxy for this bean if you intend to refer to it from a singleton". The test
`anUnproxiedRequestBeanInASingletonFailsAtRefreshEvenWithTheScopeRegistered` asserts that text.

To make it **work** without a servlet container, bind a request yourself. That is all `RequestScope`
needs:

```java
var attributes = new ServletRequestAttributes(new MockHttpServletRequest());
RequestContextHolder.setRequestAttributes(attributes);
Visit first = ctx.getBean(Visit.class);          // created and stored in the mock request
ctx.getBean(Visit.class) == first;               // true
attributes.requestCompleted();                   // runs @PreDestroy, like FrameworkServlet's finally
```

(`bindingARequestToTheThreadByHandMakesTheScopeWork`.) Registering only the one scope,
`beanFactory.registerScope("request", new RequestScope())`, works the same
(`registeringOnlyRequestScopeByHandAlsoWorks`). `RequestScope` has no state of its own; it is a thin
adapter from the `Scope` SPI to whatever `RequestAttributes` is bound to the current thread.

## 3. One `LoginAction` per HTTP request

```
LoginActions created during startup = 0
GET /login?user=alice
  new LoginAction#1                      on http-nio-auto-1-exec-1
  @PostConstruct LoginAction#1           on http-nio-auto-1-exec-1
  @PreDestroy LoginAction#1 user=alice   on http-nio-auto-1-exec-1
  response: {"controllerSees":"LoginAction#1 user=alice","serviceSees":"LoginAction#1 user=alice","requestAttribute":"LoginAction#1",...}
GET /login?user=bob
  new LoginAction#2                      on http-nio-auto-1-exec-2
  ...
```

The controller and `GreetingService` are singletons that both inject `LoginAction` through their
constructors, yet **no `LoginAction` exists after startup**: what they got is the proxy. The first
call in a request (`loginAction.setUser(user)`) creates `LoginAction#1` on the Tomcat worker
thread and runs `@PostConstruct` on it. The service then reads `user=alice` from **the same object**,
because its proxy resolves to the same target. The second request gets `#2`. Each instance's
`@PreDestroy` runs on its own request thread, after the handler has returned.

### What one proxy call does

```
loginAction.setUser("alice")                   // CGLIB proxy, a singleton
 └─ DynamicAdvisedInterceptor.intercept
     └─ SimpleBeanTargetSource.getTarget()
         └─ beanFactory.getBean("scopedTarget.loginAction")
             └─ doGetBean → scope branch → RequestScope.get("scopedTarget.loginAction", factory)
                 └─ AbstractRequestAttributesScope.get
                     attributes = RequestContextHolder.currentRequestAttributes()   // ThreadLocal
                     obj = attributes.getAttribute(name, SCOPE_REQUEST)              // request.getAttribute
                     if (obj == null) { obj = factory.getObject();                   // createBean
                                        attributes.setAttribute(name, obj, ...); }   // request.setAttribute
 └─ target.setUser("alice")
```

This runs on **every** method call through the proxy, not just the first per request. After the first
call it is a `ThreadLocal` read plus a `request.getAttribute`, cheap but not free; calling a
request-scoped bean in a tight loop pays it each time.

### Why the service sees what the controller set (check question 1)

Both singletons hold **the same proxy**, and the proxy holds **no state**: it stores no target and no
`user`. On each call it re-resolves the target from the request that is bound to the current thread.
Within one request, controller and service run on the same thread with the same bound
`RequestAttributes`, so both lookups hit the same `scopedTarget.loginAction` request attribute,
which is the object the first call created. State is shared because the **storage is the request**,
not because the beans share a field.

### `@PreDestroy` at the end of the request

When `createBean` finishes a bean with a non-singleton, non-prototype scope,
`registerDisposableBeanIfNecessary` calls `scope.registerDestructionCallback(beanName,
new DisposableBeanAdapter(...))`. `RequestScope` forwards it to the bound
`ServletRequestAttributes`, which keeps it in a map. `FrameworkServlet.processRequest` ends with:

```java
finally {
    resetContextHolders(request, previousLocaleContext, previousAttributes);
    if (requestAttributes != null) {
        requestAttributes.requestCompleted();   // runs the destruction callbacks, updates session attrs
    }
    ...
}
```

So destruction is **after** the handler and the response body, on the request thread. That's why
`App` waits for the `@PreDestroy` event before printing: the HTTP client can receive the response
before the server thread reaches the `finally`.

## 4. What is really injected

```
  'loginAction'              scope=singleton class=ScopedProxyFactoryBean autowireCandidate=true
  'scopedTarget.loginAction' scope=request   class=LoginAction autowireCandidate=false
  getBean("loginAction").getClass()  = LoginAction$$SpringCGLIB$$0
  AopUtils.isCglibProxy(..)          = true
  same proxy every time?             = true
  getBeanNamesForType(LoginAction)   = [scopedTarget.loginAction, loginAction]
```

`@RequestScope` is a composed annotation:

```java
@Scope(WebApplicationContext.SCOPE_REQUEST)
public @interface RequestScope {
    @AliasFor(annotation = Scope.class)
    ScopedProxyMode proxyMode() default ScopedProxyMode.TARGET_CLASS;
}
```

so it equals `@Scope(value = "request", proxyMode = ScopedProxyMode.TARGET_CLASS)`
(`requestScopeIsShorthandForScopeRequestWithATargetClassProxy` reads the merged annotation). When
component scanning (or `@Bean` processing) sees a proxy mode other than `NO`,
`ScopedProxyUtils.createScopedProxy` rewrites the registration:

1. The original definition is re-registered as **`scopedTarget.loginAction`**, scope `request`, with
   `autowireCandidate=false` and `primary=false`.
2. A new **`loginAction`** definition of type `ScopedProxyFactoryBean` takes the original name. It is a
   singleton `FactoryBean`; its `getObject()` returns a CGLIB subclass of `LoginAction` whose target
   source is `SimpleBeanTargetSource(beanFactory, "scopedTarget.loginAction")`. The original
   `autowireCandidate` and `primary` flags move to this definition.

Both names show up in `getBeanNamesForType(LoginAction.class)`, because the target really is a
`LoginAction`. Injection by type is still unambiguous because the target is **not an autowire
candidate**. That is the only reason `@Autowired LoginAction` doesn't throw
`NoUniqueBeanDefinitionException` here.

The CGLIB proxy is instantiated with Objenesis, so `LoginAction`'s constructor does **not** run for
it: that is why "created during startup = 0" holds even though a proxy object exists. The proxy also
implements `ScopedObject` (so `((ScopedObject) proxy).getTargetObject()` and `removeFromScope()`
work) and `AopInfrastructureBean`.

```
  registeredScopeNames               = [request, session, application]
  RequestContextFilter beans         = [requestContextFilter]
```

Boot's servlet context has a `ServletContext`, so `application` is registered too. The filter is the
next section.

### Who binds the request to the thread

`RequestContextHolder` keeps the current `RequestAttributes` in a `ThreadLocal` (or an
`InheritableThreadLocal`, on request). Two components bind it:

- **`FrameworkServlet.processRequest`** (so every `DispatcherServlet` request) saves the previous
  attributes, binds new `ServletRequestAttributes`, and in `finally` restores the previous ones and
  calls `requestCompleted()`. This alone is enough for beans used from controllers, services and
  interceptors.
- **`RequestContextFilter`** does the same around the whole filter chain. Boot's
  `WebMvcAutoConfiguration` registers an `OrderedRequestContextFilter` unless you define one (or a
  `RequestContextListener`). It exists for code that runs **outside** `DispatcherServlet`: servlet
  filters, other servlets, JSF.

With both active, a request is bound twice: the filter's `ServletRequestAttributes` first, then
`FrameworkServlet`'s own (it builds a new one whenever the previous attributes are
`ServletRequestAttributes`) for the duration of `DispatcherServlet`. Both wrap the same
`HttpServletRequest`, so they see the same `scopedTarget.*` attributes and the same bean. A
destruction callback, however, belongs to whichever attributes object was bound when the bean was
**created**: a bean first touched in a filter is destroyed when the filter completes; one first
touched in a controller, when `DispatcherServlet` completes.

## 5. Pitfall: the proxy on another thread

```
GET /login/async?user=carol
  response: {"onRequestThread":"carol",
             "onPoolThread":"ScopeNotActiveException: Error creating bean with name 'scopedTarget.loginAction': Scope 'request' is not active for the current thread",
             "rootCause":"IllegalStateException: No thread-bound request found: ..."}
```

The controller calls `loginAction::getUser` from `CompletableFuture.supplyAsync`, which runs on
`ForkJoinPool.commonPool`. That thread has no bound `RequestAttributes`, so the proxy's lookup fails.
The caller sees a **`ScopeNotActiveException`**; "No thread-bound request found" is its **cause**.
The same happens in `@Async` methods, `@Scheduled` jobs, `parallelStream()`, virtual threads you
start yourself, and reactive operators that hop threads.

Fixes, best first:

1. **Copy the values out** on the request thread and pass plain data
   (`var user = loginAction.getUser(); supplyAsync(() -> use(user))`). The request-scoped object
   should not escape its request anyway: the async work may outlive it, and `@PreDestroy` may already
   have run.
2. **Propagate the attributes** with a `TaskDecorator` that captures
   `RequestContextHolder.currentRequestAttributes()` and sets/resets it around the task (Boot applies a
   `TaskDecorator` bean to its auto-configured `ThreadPoolTaskExecutor`). The bean is then shared across
   threads, and `LoginAction` is not thread-safe.
3. `RequestContextFilter.setThreadContextInheritable(true)` uses an `InheritableThreadLocal`, which
   only helps for threads **created** by the request thread, not pooled ones. The Javadoc warns
   against it with thread pools.

---

## Summary

| Situation | What happens |
|---|---|
| `@Scope("request")` in a plain `AnnotationConfigApplicationContext` | starts; `getBean` → `IllegalStateException: No Scope registered for scope name 'request'` |
| ...injected into a singleton (no proxy) | `refresh()` fails, same root cause |
| scope registered, called outside a request | `ScopeNotActiveException` ← `IllegalStateException: No thread-bound request found` |
| plain `@Scope("request")` injected into a singleton in a web app | startup fails: `UnsatisfiedDependencyException` ← `ScopeNotActiveException` ("consider defining a scoped proxy") |
| `@RequestScope` (or `proxyMode = TARGET_CLASS`) injected into a singleton | singleton proxy; target created on first call per request |
| two calls in the same request (any bean, any injection point) | same target, stored as request attribute `scopedTarget.<name>` |
| next request | new target, new `@PostConstruct` |
| end of request | `requestCompleted()` → `@PreDestroy`, on the request thread |
| proxy used on a pool thread | `ScopeNotActiveException` at call time |
| `final` method on the proxy | runs on the empty proxy instance, never reaches the target |

## Corrections to the lesson's claims

Everything the request-scope lesson claimed is confirmed by the output and tests above, with these
refinements:

- **"Plain `@Scope("request")` without proxy fails at startup with 'Scope 'request' is not active
  for the current thread'."** True in a web app, but that text is the message of a
  `ScopeNotActiveException` buried in the chain. The top-level exception is
  `UnsatisfiedDependencyException`, and the root cause is `IllegalStateException: No thread-bound
  request found`. In a context **without** web scopes the message is different (`No Scope registered
  ...`) and the wrapper is a plain `BeanCreationException`.
- **"Other threads → 'No thread-bound request found'."** That is the root cause. What your code catches
  is `ScopeNotActiveException` ("Scope 'request' is not active for the current thread").
- **"Each proxy call → getBean(scopedTarget) → RequestScope.get."** Correct, and worth stressing: it is
  **every** call, with no caching in the proxy.
- **"Two definitions: singleton CGLIB proxy `loginAction`."** Precisely: the singleton definition is a
  `ScopedProxyFactoryBean` (a `FactoryBean`) whose product is the CGLIB proxy. Both bean names
  match `getBeanNamesForType(LoginAction.class)`; only `autowireCandidate=false` on the target keeps
  injection unambiguous.
- **"Boot also registers `RequestContextFilter`."** Correct (`OrderedRequestContextFilter`), and it
  binds a second `ServletRequestAttributes` around the one `FrameworkServlet` binds. Destruction
  callbacks run with the attributes that were bound when the bean was created.
- **"Web scopes exist only in a web-aware context."** True by default, but section 2 shows that
  "web-aware" just means "someone called `registerScope`". Any context plus
  `registerWebApplicationScopes` (or `registerScope("request", new RequestScope())`) and a bound
  `RequestAttributes` works, which is how `spring-test` makes request scope work in tests.

## Pitfalls (beyond the docs)

- **`@SpringBootTest` binds a request to the test thread.** In the default `MOCK` web environment,
  Boot activates `ServletTestExecutionListener`, which binds a `MockHttpServletRequest` around each test
  method. Calling a request-scoped proxy directly in a test therefore **works**, and all calls in one
  test method share one instance; each `mockMvc.perform` binds its own request and restores the test's
  afterwards (`theTestThreadItselfHasAMockRequestBound`). A test can pass while the same call fails in
  production from a `@Scheduled` job.
- **`final` (and `private`) methods skip the proxy.** CGLIB can only override what's overridable. A
  `final` method called on the proxy runs on the proxy object itself, whose fields were never
  initialised (Objenesis), so `finalGetUser()` returns `null` even though the target has `alice`.
  No error, just wrong data. The same applies to a `final` class: proxy creation fails at startup.
- **`getClass()` is the proxy class** (`LoginAction$$SpringCGLIB$$0`). Use `AopUtils.getTargetClass` /
  `ClassUtils.getUserClass`, and never compare the proxy with a target by `==`.
- **No `-parameters` without the Boot Gradle plugin.** Since Spring 6.1, MVC needs `-parameters` to
  read `@RequestParam` names; the Boot plugin adds it, plain `java` doesn't. The first run of this
  module failed with "Name for argument of type [java.lang.String] not specified". The controller
  therefore uses `@RequestParam("user")`.
- **Request scope is not a cache.** Every request gets new instances: a request-scoped bean that loads
  data in `@PostConstruct` reloads it per request, by design. If several beans need "the current user",
  one request-scoped holder is fine; for cross-request data use a singleton cache.
- **WebFlux has no request scope.** `RequestScope` depends on `RequestContextHolder`, a servlet
  `ThreadLocal`. In a reactive app use the exchange attributes or the Reactor `Context`.
- **Alternatives to a proxy**: `ObjectProvider<LoginAction>` (call `getObject()` per request) or a
  method parameter. Both make the per-request lookup explicit and avoid the `final`-method trap.

## Things to try

1. **Remove the proxy.** Replace `@RequestScope` on `LoginAction` with `@Scope("request")`. Predict
   which bean fails first (`GreetingService` or `LoginController`) and the top-level exception type of
   `./gradlew :01-ioc-container:request-scope-demo:run`. Then switch to `proxyMode = INTERFACES` and
   predict what happens, given that `LoginAction` implements no interface.
2. **Touch it in a filter.** Add a `OncePerRequestFilter` `@Component` that calls
   `loginAction.setUser("filter")` before `chain.doFilter`. Predict what `/login?user=alice` returns
   for `controllerSees`, and whether `@PreDestroy` now runs from `RequestContextFilter` or from
   `FrameworkServlet` (print a stack trace in `destroy()` to check). Then give your filter
   `@Order(Ordered.HIGHEST_PRECEDENCE)` so it runs before `OrderedRequestContextFilter`, and predict the
   exception.
3. **Propagate to the pool.** Give `/login/async` a `ThreadPoolTaskExecutor` with a `TaskDecorator` that
   copies `RequestContextHolder` attributes. Predict `onPoolThread`, and whether `@PreDestroy` can now
   run while the async task still uses the bean (add a `Thread.sleep` to check).
4. **Session scope.** Add a `@SessionScope` `Cart`, call `/login` twice with the same `MockHttpSession`
   in a MockMvc test, and predict how many `Cart`s exist and when its `@PreDestroy` runs (hint:
   `session.invalidate()`).
5. **Escape the request.** Store the target from `ScopedObject.getTargetObject()` in a static field
   during one request and read `getUser()` from it in the next. Predict the value, then explain why the
   proxy would have given a different answer.

## References

- [Bean Scopes: Request, Session, Application, and WebSocket Scopes](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other)
- [Scoped Beans as Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other-injection)
- [WebSocket scope (STOMP)](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/scope.html)
- [`RequestScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/RequestScope.html)
- [`@RequestScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/annotation/RequestScope.html)
- [`RequestContextHolder` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/RequestContextHolder.html)
- [`RequestContextFilter` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/filter/RequestContextFilter.html)
- [`WebApplicationContextUtils#registerWebApplicationScopes` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/support/WebApplicationContextUtils.html)
- [`ScopedProxyFactoryBean` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/scope/ScopedProxyFactoryBean.html)
- [`ScopeNotActiveException` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/ScopeNotActiveException.html)
- [Spring Boot: Testing with a mock environment](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html#testing.spring-boot-applications.with-mock-environment)

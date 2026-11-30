# Session scope: one bean per HttpSession, shared by every request in it

A **session-scoped** bean lives as long as one `HttpSession`: the first use in a session creates it,
every later request with the same session cookie gets that same object back, and `@PreDestroy` runs
when the session is invalidated or times out. Like request scope, a singleton controller can still
inject it, because what it really gets is a **singleton CGLIB proxy** that looks the current target up
on every call. Unlike request scope, the target outlives the request and is **shared by every request
of that session at the same time**, which is where the trouble starts. This module runs a small
Spring Boot web app on a real embedded Tomcat, talks to it with two "browsers" (two `HttpClient`s with
their own cookie jars), logs every lifecycle callback and every `HttpSession` attribute event, and
backs each claim with a MockMvc test.

It shows:

- **one instance per session**: the same `UserPreferences` across requests that carry the same
  `JSESSIONID`, a different one for another session, and **the first call through the proxy creating
  the `HttpSession`** (and the `Set-Cookie`);
- where it lives: the raw target as session attribute **`scopedTarget.userPreferences`**, plus a
  second attribute holding a **`DestructionCallbackBindingListener`**, which is what runs
  **`@PreDestroy` on `invalidate()` or timeout**;
- **Spring re-setting the session attribute at the end of every request** that used it
  (`updateAccessedSessionAttributes`), visible as `attributeReplaced` events from Tomcat;
- the traps: **8 concurrent requests in one session corrupting a shared `ArrayList`** (and the same
  code being safe in request scope), what the **session mutex** does and does not protect,
  **serialization** of the proxy and of the target, removing the bean's attribute by hand, and Tomcat
  rounding **`server.servlet.session.timeout` to whole minutes**.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. Like its sibling [request-scope-demo](../request-scope-demo), this
module adds Spring Boot **4.2.0**, the Boot line built on Framework 7.1.0. In
[build.gradle.kts](build.gradle.kts):

| Dependency | Why |
|---|---|
| `platform("org.springframework.boot:spring-boot-dependencies:4.2.0")` | The BOM. Aligns every Boot module, Tomcat 11, Jackson and the test libraries (it also lifts JUnit to 6.x in this module). |
| `spring-boot-starter-webmvc` | Spring MVC, embedded Tomcat (a real session manager that creates, expires and invalidates sessions), Jackson, and `jakarta.annotation-api` for `@PostConstruct` / `@PreDestroy`. |
| `spring-boot-starter-webmvc-test` (test) | `spring-test` (MockMvc, `MockHttpSession`), `@SpringBootTest`, `@AutoConfigureMockMvc`. |

The module uses the BOM, not the Boot Gradle plugin, so there is no `-parameters` flag; that is why
every `@RequestParam` names its parameter explicitly (see the sibling's README for the details).

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: starts the Boot app on a random port and drives it with two cookie-keeping `HttpClient`s (`alice`, `bob`), printing the events each request caused. |
| [SessionScopeApplication](src/main/java/dev/shermuhammad/ioc/web/SessionScopeApplication.java) | `@SpringBootApplication`. |
| [UserPreferences](src/main/java/dev/shermuhammad/ioc/web/beans/UserPreferences.java) | The docs' example: `@Component @SessionScope`, `Serializable`, holds a `theme` and an unsynchronized `ArrayList`, records `new` / `@PostConstruct` / `@PreDestroy`. |
| [PreferencesService](src/main/java/dev/shermuhammad/ioc/web/beans/PreferencesService.java) | A singleton `@Service` that injects `UserPreferences` and reads it back. |
| [RequestCart](src/main/java/dev/shermuhammad/ioc/web/beans/RequestCart.java) | The same unsynchronized `ArrayList` code, but `@RequestScope`: the contrast for the race. |
| [SessionNote](src/main/java/dev/shermuhammad/ioc/web/beans/SessionNote.java) | A `@SessionScope` bean that does **not** implement `Serializable`. |
| [PreferencesController](src/main/java/dev/shermuhammad/ioc/web/PreferencesController.java) | `/ping` (touches nothing), `/prefs`, `/prefs/theme`, `/prefs/add`, `/prefs/count`, `/cart/add`, `/logout` (`invalidate()`), `/prefs/expire` (`setMaxInactiveInterval`). |
| [SessionAttributeLog](src/main/java/dev/shermuhammad/ioc/web/SessionAttributeLog.java) | An `HttpSessionListener` + `HttpSessionAttributeListener` bean. Boot registers it with Tomcat, so the output shows what the container does with the session. |
| [Events](src/main/java/dev/shermuhammad/ioc/support/Events.java), [Ids](src/main/java/dev/shermuhammad/ioc/support/Ids.java) | Callbacks record into a list (they run on Tomcat threads), and instance numbering. |
| [SessionScopeWebTest](src/test/java/dev/shermuhammad/ioc/SessionScopeWebTest.java) | 14 `@SpringBootTest` + MockMvc tests: per-session identity, session creation, the two session attributes, the two bean definitions, `@PreDestroy` on invalidate, the write-back, the mutex, one instance under concurrent first access, the `ArrayList` race and its request-scope contrast, and the "remove only the bean attribute" trap. |
| [ScopedProxySerializationTest](src/test/java/dev/shermuhammad/ioc/ScopedProxySerializationTest.java) | 4 tests: a deserialized proxy reconnects by bean name, the proxy is `Serializable` even when the bean class is not, the target is not, and the factory's serialization id. |
| [SessionTimeoutTest](src/test/java/dev/shermuhammad/ioc/SessionTimeoutTest.java) | 2 tests on a real Tomcat: the 30-minute default, and `90s` becoming 1 minute. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:session-scope-demo:run
./gradlew :01-ioc-container:session-scope-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 / Spring Boot 4.2.0. Session ids,
Tomcat thread numbers and the sizes in section 4 change on every run:

```
== 1. After startup: a singleton proxy, no UserPreferences yet ==
UserPreferences created during startup = 0
  'userPreferences'               scope=singleton class=ScopedProxyFactoryBean autowireCandidate=true
  'scopedTarget.userPreferences'  scope=session   class=UserPreferences autowireCandidate=false
  getBean("userPreferences").getClass()  = UserPreferences$$SpringCGLIB$$0
  AopUtils.isCglibProxy(..)              = true
  registeredScopeNames                   = [request, session, application]
  Tomcat Context.getSessionTimeout()     = 30 min

== 2. The first call through the proxy creates the HttpSession ==
alice: GET /ping
    Set-Cookie: (none)
    response:   pong, session=none
alice: GET /prefs
    session created 6E06C7                 on http-nio-auto-1-exec-2
    new UserPreferences#1                  on http-nio-auto-1-exec-2
    @PostConstruct UserPreferences#1       on http-nio-auto-1-exec-2
      session.attributeAdded    ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-2
      session.attributeAdded    scopedTarget.userPreferences on http-nio-auto-1-exec-2
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-2
    Set-Cookie: JSESSIONID=6E06C7...
    response:   {"controllerSees":"UserPreferences#1 theme=light","serviceSees":"UserPreferences#1 theme=light","session":"6E06C7"}

== 3. Same session -> same instance; another session -> another instance ==
alice: GET /prefs/theme?value=dark
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-3
    Set-Cookie: (none)
    response:   {"controllerSees":"UserPreferences#1 theme=dark","serviceSees":"UserPreferences#1 theme=dark","session":"6E06C7"}
alice: GET /prefs
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-4
    Set-Cookie: (none)
    response:   {"controllerSees":"UserPreferences#1 theme=dark","serviceSees":"UserPreferences#1 theme=dark","session":"6E06C7"}
bob: GET /prefs
    session created 8220EE                 on http-nio-auto-1-exec-5
    new UserPreferences#2                  on http-nio-auto-1-exec-5
    @PostConstruct UserPreferences#2       on http-nio-auto-1-exec-5
      session.attributeAdded    ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-5
      session.attributeAdded    scopedTarget.userPreferences on http-nio-auto-1-exec-5
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-5
    Set-Cookie: JSESSIONID=8220EE...
    response:   {"controllerSees":"UserPreferences#2 theme=light","serviceSees":"UserPreferences#2 theme=light","session":"8220EE"}
UserPreferences created so far = 2

== 4. Pitfall: 8 concurrent requests in ONE session, each adding 100000 items ==
session-scoped UserPreferences (one ArrayList shared by all 8 requests):
    {"thread":"http-nio-auto-1-exec-6","result":"size=352569"}
    {"thread":"http-nio-auto-1-exec-7","result":"size=415194"}
    {"thread":"http-nio-auto-1-exec-10","result":"size=361081"}
    {"thread":"http-nio-auto-1-exec-8","result":"size=421478"}
    {"thread":"http-nio-auto-1-exec-2","result":"size=399324"}
    {"thread":"http-nio-auto-1-exec-9","result":"size=393679"}
    {"thread":"http-nio-auto-1-exec-1","result":"size=430633"}
    {"thread":"http-nio-auto-1-exec-3","result":"size=377204"}
  itemCount = 430633, expected 800000 -> LOST 369367 updates
request-scoped RequestCart (one ArrayList per request), same session:
    {"thread":"http-nio-auto-1-exec-5","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-6","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-2","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-10","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-9","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-3","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-8","result":"size=100000"}
    {"thread":"http-nio-auto-1-exec-7","result":"size=100000"}

== 5. session.invalidate() -> @PreDestroy ==
alice: GET /logout
    session destroyed 6E06C7               on http-nio-auto-1-exec-1
      session.attributeRemoved  scopedTarget.userPreferences on http-nio-auto-1-exec-1
    @PreDestroy UserPreferences#1 theme=dark on http-nio-auto-1-exec-1
      session.attributeRemoved  ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-1
    Set-Cookie: (none)
    response:   invalidated
alice: GET /prefs
    session created B5C577                 on http-nio-auto-1-exec-4
    new UserPreferences#3                  on http-nio-auto-1-exec-4
    @PostConstruct UserPreferences#3       on http-nio-auto-1-exec-4
      session.attributeAdded    ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-4
      session.attributeAdded    scopedTarget.userPreferences on http-nio-auto-1-exec-4
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-4
    Set-Cookie: JSESSIONID=B5C577...
    response:   {"controllerSees":"UserPreferences#3 theme=light","serviceSees":"UserPreferences#3 theme=light","session":"B5C577"}

== 6. Session timeout -> @PreDestroy ==
bob: GET /prefs/expire?seconds=1
    Set-Cookie: (none)
    response:   maxInactiveInterval=1s
(2.5 s later)
bob: GET /prefs
    session destroyed 8220EE               on http-nio-auto-1-exec-2
      session.attributeRemoved  scopedTarget.userPreferences on http-nio-auto-1-exec-2
    @PreDestroy UserPreferences#2 theme=light on http-nio-auto-1-exec-2
      session.attributeRemoved  ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-2
    session created F96D65                 on http-nio-auto-1-exec-2
    new UserPreferences#4                  on http-nio-auto-1-exec-2
    @PostConstruct UserPreferences#4       on http-nio-auto-1-exec-2
      session.attributeAdded    ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences on http-nio-auto-1-exec-2
      session.attributeAdded    scopedTarget.userPreferences on http-nio-auto-1-exec-2
      session.attributeReplaced scopedTarget.userPreferences on http-nio-auto-1-exec-2
    Set-Cookie: JSESSIONID=F96D65...
    response:   {"controllerSees":"UserPreferences#4 theme=light","serviceSees":"UserPreferences#4 theme=light","session":"F96D65"}
```

The rest of this README explains every line.

---

## 1. After startup: a singleton proxy, no target yet

```
UserPreferences created during startup = 0
  'userPreferences'               scope=singleton class=ScopedProxyFactoryBean autowireCandidate=true
  'scopedTarget.userPreferences'  scope=session   class=UserPreferences autowireCandidate=false
  getBean("userPreferences").getClass()  = UserPreferences$$SpringCGLIB$$0
```

`@SessionScope` is a composed annotation, meta-annotated with `@Scope("session")` and an
`@AliasFor` `proxyMode` attribute that **defaults to `TARGET_CLASS`**
(`sessionScopeIsShorthandForScopeSessionWithATargetClassProxy`):

```java
@Scope(WebApplicationContext.SCOPE_SESSION)
public @interface SessionScope {
    @AliasFor(annotation = Scope.class)
    ScopedProxyMode proxyMode() default ScopedProxyMode.TARGET_CLASS;
}
```

When component scanning finds a scoped-proxy bean, `ScopedProxyUtils.createScopedProxy` splits it
into **two bean definitions**, exactly as for request scope:

| Bean name | Scope | Class | What it is |
|---|---|---|---|
| `userPreferences` | singleton | `ScopedProxyFactoryBean` | a `FactoryBean` whose product is the CGLIB proxy that every injection point gets |
| `scopedTarget.userPreferences` | `session` | `UserPreferences` | the real bean; `autowireCandidate=false` so injecting `UserPreferences` is not ambiguous |

Nothing session-scoped is created during `refresh()`: the controller and the service received the
proxy, and the proxy does nothing until a method is called. The `session` scope itself is a
`org.springframework.web.context.request.SessionScope` object registered by the web-aware context
(`WebApplicationContextUtils.registerWebApplicationScopes`; the sibling module shows what happens
without it).

```
  Tomcat Context.getSessionTimeout()     = 30 min
```

Boot's `server.servlet.session.timeout` defaults to **30 minutes**, and Boot hands it to Tomcat's
`Context.setSessionTimeout(int minutes)`. More on the unit in [section 6](#6-session-timeout).

## 2. The first call through the proxy creates the `HttpSession`

```
alice: GET /ping
    Set-Cookie: (none)
alice: GET /prefs
    session created 6E06C7
    new UserPreferences#1
    @PostConstruct UserPreferences#1
      session.attributeAdded    ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences
      session.attributeAdded    scopedTarget.userPreferences
      session.attributeReplaced scopedTarget.userPreferences
    Set-Cookie: JSESSIONID=6E06C7...
```

`/ping` injects nothing session-scoped, so no session and no cookie. `/prefs` calls
`preferences.label()` on the proxy, and that one call does all of this, in this order:

1. The proxy's interceptor asks the bean factory for `scopedTarget.userPreferences`. The definition
   says `session`, so `AbstractBeanFactory.doGetBean` delegates to the registered `SessionScope`.
2. **`SessionScope.get(name, objectFactory)`** first fetches the mutex:
   `RequestContextHolder.currentRequestAttributes().getSessionMutex()`, which calls
   `WebUtils.getSessionMutex(obtainSession())`, and `obtainSession()` is `request.getSession(true)`.
   **That is the moment the session is created** (`session created 6E06C7`), before Spring even
   looks for the bean. So any call through a session-scoped proxy creates a session, even a getter
   (`theFirstProxyCallCreatesTheSession`).
3. Inside `synchronized (mutex)`, `AbstractRequestAttributesScope.get` reads the session attribute
   `scopedTarget.userPreferences`. It's `null`, so it calls `objectFactory.getObject()`, i.e. the
   normal `createBean`: constructor, injection, `@PostConstruct`.
4. Still inside `createBean`, `registerDisposableBeanIfNecessary` sees a `@PreDestroy` method and calls
   `scope.registerDestructionCallback`, which stores a `DestructionCallbackBindingListener` as session
   attribute `org.springframework.web.context.request.ServletRequestAttributes.DESTRUCTION_CALLBACK.scopedTarget.userPreferences`.
   That's why **the callback attribute is added before the bean's own attribute**.
5. Back in `AbstractRequestAttributesScope.get`, `attributes.setAttribute(name, bean, SCOPE_SESSION)`
   stores the raw target (`attributeAdded scopedTarget.userPreferences`), then reads it back
   immediately. The source comment says why: reading it registers it "for implicit session attribute
   updates" (step 6).
6. When the request completes, `ServletRequestAttributes.requestCompleted()` calls
   **`updateAccessedSessionAttributes()`**, which calls `session.setAttribute` again with the same
   object: `attributeReplaced`. See [section 3](#3-same-session-same-instance-another-session-another-instance).

`SessionScope` is a ten-line subclass of `AbstractRequestAttributesScope`, the same base class as
`RequestScope`. The only differences are `getScope()` returning `RequestAttributes.SCOPE_SESSION`
(so attributes go to the `HttpSession` instead of the `HttpServletRequest`), the session id as the
conversation id, and the `synchronized (mutex)` around `get` and `remove`.

### Where the object is stored (check question 2)

In the `HttpSession`, as two attributes (`theTargetAndItsDestructionCallbackAreSessionAttributes`):

| Session attribute | Value |
|---|---|
| `scopedTarget.userPreferences` | the raw `UserPreferences` (not the proxy) |
| `org.springframework.web.context.request.ServletRequestAttributes.DESTRUCTION_CALLBACK.scopedTarget.userPreferences` | a `DestructionCallbackBindingListener` wrapping the `@PreDestroy` call |

Neither the singleton cache nor any Spring map holds the target. The container's only link to it is
the session, which is why the target dies with the session.

## 3. Same session, same instance; another session, another instance

```
alice: GET /prefs/theme?value=dark
      session.attributeReplaced scopedTarget.userPreferences
    response:   {"controllerSees":"UserPreferences#1 theme=dark","serviceSees":"UserPreferences#1 theme=dark",...}
alice: GET /prefs
      session.attributeReplaced scopedTarget.userPreferences
    response:   {"controllerSees":"UserPreferences#1 theme=dark",...}
bob: GET /prefs
    session created 8220EE
    new UserPreferences#2
```

Alice's client sends her `JSESSIONID` cookie, Tomcat finds the same session, and
`AbstractRequestAttributesScope.get` finds the attribute: no constructor, no `@PostConstruct`. The
`dark` set in one request is still there in the next one, and the singleton `PreferencesService`
sees the same target as the controller, because both hold the same proxy and the proxy resolves
against whatever request is bound to the current thread. Bob has no cookie, so he gets a new session
and `UserPreferences#2`. The tests: `sameSessionGetsTheSameInstanceAcrossRequests`,
`differentSessionsGetDifferentInstances`, `theServiceSeesTheSameTargetAsTheController`.

### Why every request ends with `attributeReplaced`

`ServletRequestAttributes.getAttribute(name, SCOPE_SESSION)` remembers each session attribute it
returns in `sessionAttributesToUpdate`. At request end, `updateAccessedSessionAttributes` calls
`session.setAttribute(name, value)` again for each of them, **if** the attribute still holds that same
object and the value is not an immutable type (`String`, `Boolean`, `Character` and the standard
number wrappers such as `Integer`, `Long` and `BigDecimal` are skipped). Attributes the request didn't touch are not re-set
(`springWritesAccessedSessionBeansBackAtTheEndOfEveryRequest`: 2 calls on the creating request,
1 on the next, 0 for `/ping`).

Why bother re-setting the same object? Because a session may be **replicated or persisted** (Tomcat
clustering, Spring Session with Redis or JDBC). Those implementations usually write an attribute only
when `setAttribute` is called. `theme` was changed by calling a setter on an object already in the
session, which nobody would otherwise notice. The re-set marks it dirty. Tomcat reports it to
`HttpSessionAttributeListener`s as `attributeReplaced`; `HttpSessionBindingListener.valueUnbound` is
not called because old and new value are the same object.

## 4. Pitfall: concurrent requests in one session

```
session-scoped UserPreferences (one ArrayList shared by all 8 requests):
    {"thread":"http-nio-auto-1-exec-6","result":"size=352569"}
    ...
  itemCount = 430633, expected 800000 -> LOST 369367 updates
request-scoped RequestCart (one ArrayList per request), same session:
    {"thread":"http-nio-auto-1-exec-5","result":"size=100000"}
    ...
```

### What goes wrong (check question 1)

A session is not a thread. A browser with two tabs, a page firing parallel XHR/`fetch` calls, or a
double-click on a submit button sends **concurrent requests with the same cookie**. Tomcat serves each
on its own worker thread, each thread binds its own `ServletRequestAttributes`, and each proxy call
resolves to **the same target object** in the same session. Eight threads then run
`items.add(...)` on one `ArrayList` at once. `ArrayList.add` is `size++` plus a write into
`elementData` (and sometimes a grow-and-copy); interleaved, threads overwrite each other's slots and
lose increments. Here 369,367 of 800,000 adds vanished. Other runs can throw
`ArrayIndexOutOfBoundsException` (the controller would report it as the `result`), or leave `null`s
in the list. Plain fields have the same problem in a milder form: no visibility guarantee, and
check-then-act races (`if (cart.isEmpty()) cart.add(...)`).

`RequestCart` runs the identical code and is always exact, because a request-scoped bean is created
per request: a request runs on one thread at a time, so **no two threads ever share an instance**. The
proxy is shared in both cases; the target is not. The tests:
`concurrentRequestsInOneSessionCorruptTheSharedArrayList` (asserts a lost update within 5 rounds) and
`theSameCodeIsSafeInRequestScope`.

### What the session mutex does protect

`SessionScope.get` and `remove` run inside `synchronized (WebUtils.getSessionMutex(session))`. That
mutex is the `WebUtils.SESSION_MUTEX_ATTRIBUTE` session attribute if an `HttpSessionMutexListener`
registered one, and **otherwise the `HttpSession` object itself** (Boot registers no such listener:
`withoutAMutexListenerTheSessionItselfIsTheMutex`). The lock covers only the lookup-or-create step,
so two concurrent first requests cannot both create a `UserPreferences`
(`concurrentFirstAccessStillCreatesExactlyOneInstance`: 16 simultaneous first calls, one instance).
The lock is released before the proxy calls `addItems` on the target, so **method calls on the target
are not synchronized at all**.

### Fixes

- Make the bean itself thread-safe: `synchronized` methods, a `ReentrantLock`, or concurrent
  collections (`CopyOnWriteArrayList` for small, read-mostly lists; `ConcurrentHashMap`).
- Prefer immutable state: hold an immutable `List` and replace it under a lock, or keep only ids in the
  session and the data elsewhere.
- `RequestMappingHandlerAdapter.setSynchronizeOnSession(true)` serializes **all** handler calls per
  session (it synchronizes on the same `WebUtils.getSessionMutex`). It's a blunt tool: it makes tabs
  wait for each other. If you use it, register `HttpSessionMutexListener` so the mutex is a stable
  object that doesn't depend on the container returning the same session facade.

## 5. `session.invalidate()` runs `@PreDestroy`

```
alice: GET /logout
    session destroyed 6E06C7
      session.attributeRemoved  scopedTarget.userPreferences
    @PreDestroy UserPreferences#1 theme=dark
      session.attributeRemoved  ...DESTRUCTION_CALLBACK.scopedTarget.userPreferences
```

### What triggers `@PreDestroy` (check question 2)

Not the request: three requests ended in section 3 and nothing was destroyed
(`preDestroyRunsWhenTheSessionIsInvalidated` checks that too). The trigger is the **container
unbinding the callback attribute**. On `invalidate()` Tomcat first notifies `HttpSessionListener`s
(`session destroyed`), then removes every attribute. For each value that implements
`HttpSessionBindingListener` it calls `valueUnbound`. `DestructionCallbackBindingListener.valueUnbound`
runs the Runnable Spring registered in step 4, a `DisposableBeanAdapter` that calls `@PreDestroy`
(then `DisposableBean.destroy()` and a custom destroy method, if any). It runs **on the thread that
invalidated the session**, here the `/logout` request thread.

Note that `@PreDestroy` hangs off the **callback** attribute. The bean's own attribute happened to be
removed first, but the order of attribute removal is not specified. The bean itself is not a binding
listener.

The next `/prefs` with the stale cookie gets a new session and `UserPreferences#3`. Alice's old
cookie is answered with a new `Set-Cookie`.

## 6. Session timeout

```
bob: GET /prefs/expire?seconds=1
(2.5 s later)
bob: GET /prefs
    session destroyed 8220EE
      session.attributeRemoved  scopedTarget.userPreferences
    @PreDestroy UserPreferences#2 theme=light
      ...
    session created F96D65
    new UserPreferences#4
```

Timeout runs the same `valueUnbound` path as `invalidate()`. The interesting part is **when**:

- Tomcat does not expire sessions on a timer per session. A background thread checks all sessions
  periodically (by default every 60 s: `backgroundProcessorDelay` 10 s × `processExpiresFrequency`
  6), and `StandardSession.isValid()` also expires a session the moment someone looks it up. Here
  Bob's next request looked up the timed-out session, so expiry and `@PreDestroy` ran on **his request
  thread**, just before his new session was created. Without that request, it would have run on the
  `Catalina-utility` thread up to a minute later. Don't rely on `@PreDestroy` timing for anything
  precise.
- **Tomcat counts timeouts in whole minutes.** `TomcatServletWebServerFactory` passes
  `Math.max(timeout.toMinutes(), 1)` to `Context.setSessionTimeout`, so `server.servlet.session.timeout=90s`
  becomes **1 minute** and `30s` also becomes 1 minute (`SessionTimeoutTest`). A value of zero or less
  means "never time out". The per-session `setMaxInactiveInterval(seconds)` used here is not rounded.
- Until a session times out, its target and everything it references stay on the heap. 10,000 idle
  sessions × a 1 MB "cart" is 10 GB for 30 minutes. Keep session beans small.

---

## Serialization

`UserPreferences` implements `Serializable`, `SessionNote` does not. Two different objects are
involved, and they behave differently (`ScopedProxySerializationTest`):

- **The proxy** is always serializable: the generated `$$SpringCGLIB$$` class implements
  `java.io.Serializable` itself, whether or not the bean class does
  (`theProxyIsSerializableEvenWhenTheBeanClassIsNot`). It carries no session state. Its target source
  holds the bean factory, which serializes as a `SerializedBeanFactoryReference` with the factory's
  **serialization id** (the application context id, set in `GenericApplicationContext.refreshBeanFactory`),
  plus the target bean name. On deserialization the reference resolves to the live factory with that
  id, and the copy looks up `scopedTarget.userPreferences` in whatever session is bound **then**
  (`aDeserializedProxyReconnectsToTheCurrentSessionsTargetByName`). This matters when a serializable
  object that holds the proxy (another session attribute, say) is itself in the session.
- **The target** is the session attribute, so it is what gets serialized when the container persists
  sessions across a restart, replicates them in a cluster, or stores them in Redis via Spring Session.
  `SessionNote` throws `NotSerializableException` there (`theSessionAttributeItselfMustBeSerializable`).
  So does a target holding a reference to a non-serializable singleton: hold the proxy (serializable)
  or mark the field `transient` and re-fetch it.

Boot leaves Tomcat session persistence off by default (`server.servlet.session.persistent=false`), so a
non-serializable session bean works fine on one node and fails later, when someone turns on
persistence, clustering or Spring Session.

---

## Summary

| Situation | What happens |
|---|---|
| startup | singleton `ScopedProxyFactoryBean` `userPreferences`; no target, no session |
| first call through the proxy in a request without a session | `getSessionMutex()` creates the `HttpSession` (+ `Set-Cookie`); target created inside `synchronized (mutex)` |
| later requests with the same `JSESSIONID` | same target, from session attribute `scopedTarget.userPreferences` |
| another session | another target |
| end of every request that used it | `updateAccessedSessionAttributes` re-sets the attribute (`attributeReplaced`) |
| concurrent requests in one session | same target on several threads; only creation is synchronized |
| `invalidate()` or timeout | `DestructionCallbackBindingListener.valueUnbound` → `@PreDestroy`, on the invalidating or expiring thread |
| serializing the proxy | always works; reconnects by factory serialization id + bean name |
| serializing the target | needs `Serializable` on the bean class and everything it references |

## Corrections to the lesson's claims

Everything the session-scope lesson claimed is confirmed by the output and tests above, with these
refinements:

- **"`SessionScope.get` synchronizes on the session mutex."** Correct, and `remove` does too. Two
  precisions: without `HttpSessionMutexListener` the mutex is the `HttpSession` object itself, and
  the lock covers only lookup-or-create, never calls on the target. So it doesn't help with the
  `ArrayList` race at all.
- **"First access creates the session."** Correct, and even earlier than you might think: it's
  fetching the mutex (`obtainSession()`) that creates it, before Spring checks whether the bean
  exists. Any proxy call, even a read-only getter, creates a session.
- **"`@PreDestroy` runs via `DestructionCallbackBindingListener`."** Correct. The detail that matters
  is where the listener lives: in its **own** session attribute,
  `...ServletRequestAttributes.DESTRUCTION_CALLBACK.scopedTarget.userPreferences`, added *before* the
  bean's attribute. The bean is not a binding listener. Consequence: `session.removeAttribute("scopedTarget.userPreferences")`
  by hand does **not** run `@PreDestroy`; the old callback only fires later, when the next target's
  callback overwrites it (`removingOnlyTheBeanAttributeSkipsPreDestroyUntilTheCallbackIsReplaced`).
  Spring's own `SessionScope.remove` removes both.
- **"`updateAccessedSessionAttributes` re-sets attributes at request end."** Correct, but only for
  attributes **read** in that request, only if the attribute still holds the same object, and never
  for immutable types such as `String`. It also happens on the creating request, because
  `AbstractRequestAttributesScope.get` deliberately reads the attribute back after setting it.
- **"Memory lives until timeout, default 30m."** Correct. Add that Tomcat works in whole minutes
  (Boot rounds down, minimum 1) and that expiry is detected lazily, by the next lookup or a
  background sweep about every minute.
- **"Should be `Serializable` (the proxy is serializable, reconnects by name)."** Both halves are
  true but about different objects. The proxy is serializable even if the bean class is not. It
  reconnects through the bean factory's serialization id plus the bean name. The `Serializable`
  requirement is on the **target**, because that is the session attribute.

## Pitfalls (beyond the docs)

- **Accidental sessions in stateless APIs.** One session-scoped bean reachable from a REST endpoint
  gives every API client (most of which ignore cookies) a brand-new session per call, each with its
  own target, living for 30 minutes. Watch for unexpected `Set-Cookie: JSESSIONID` headers. Spring
  Security's `SessionCreationPolicy.STATELESS` stops Security from creating sessions but does not stop
  a session-scoped bean from creating one.
- **`@SpringBootTest` with MockMvc: sessions are per request unless you pass one.** Each
  `mockMvc.perform` without `.session(...)` gets a fresh `MockHttpSession`, so "the same instance across
  requests" needs an explicit `MockHttpSession` (as every test here does). `MockHttpSession` also does
  not call `HttpSessionListener`s or `HttpSessionAttributeListener`s, which is why the
  `attributeReplaced` lines only appear in the real Tomcat run.
- **Session fixation changes the id, not the bean.** Spring Security calls
  `request.changeSessionId()` on login. The attributes, and the session-scoped target, survive the id
  change. If the bean cached something user-specific before login, it is still there afterwards; clear
  it in a login success handler.
- **`final` methods, `getClass()`, and other threads** behave exactly as in the request-scope module:
  final methods bypass the proxy, `getClass()` is the proxy class, and a pool thread without a bound
  request gets `ScopeNotActiveException`. `@Async` methods therefore can't use session beans unless you
  propagate `RequestContextHolder`, and even then the session may be invalidated mid-task.
- **Spring Session and mutable beans.** With Spring Session the session lives in Redis or a database,
  and mutating a target without a `setAttribute` loses the change. `updateAccessedSessionAttributes`
  handles beans accessed through the proxy, but code that grabs the target and mutates it on another
  thread after the request has completed bypasses it.
- **WebFlux has no session scope.** Use `WebSession` attributes from the `ServerWebExchange`.

## Things to try

1. **Fix the race three ways.** Make `UserPreferences.addItems` and `itemCount` `synchronized`, rerun
   `./gradlew :01-ioc-container:session-scope-demo:run`, and predict the count in section 4. Then undo
   that, switch `items` to `CopyOnWriteArrayList`, and predict the run time compared to the lock (it
   copies the array on every add). Finally undo again and add a `WebMvcRegistrations` bean or
   `@PostConstruct` that calls `requestMappingHandlerAdapter.setSynchronizeOnSession(true)`, and predict
   whether the 8 responses now show increasing sizes in a clean sequence of 100000 steps.
2. **Register the mutex listener.** Add a `ServletListenerRegistrationBean<HttpSessionMutexListener>`.
   Predict the extra `attributeAdded` line in section 2, and whether `SessionScope.get` now locks on a
   different object.
3. **Watch the background expiry.** In `App.timeout`, remove the second `call("bob", ...)` and instead
   sleep 70 s, then print `Events.drain()`. Predict which thread runs `@PreDestroy`.
4. **Persist sessions across a restart.** Run the Boot app with
   `server.servlet.session.persistent=true`, set a theme, stop and start it again, and reuse the
   cookie (e.g. with `curl -b`). Predict whether `theme=dark` survives and whether a new
   `@PostConstruct` runs. Then add an endpoint that calls `sessionNote.setText(..)`, call it, stop the
   app, and predict what Tomcat logs while writing `SESSIONS.ser`.
5. **Remove the proxy.** Replace `@SessionScope` with `@Scope("session")` on `UserPreferences` and
   predict the startup failure and which bean triggers it first.

## References

- [Bean Scopes: Session Scope](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-session)
- [Scoped Beans as Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other-injection)
- [`SessionScope` (the Scope) Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/SessionScope.html)
- [`@SessionScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/annotation/SessionScope.html)
- [`AbstractRequestAttributesScope` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/AbstractRequestAttributesScope.html)
- [`ServletRequestAttributes` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/ServletRequestAttributes.html)
- [`DestructionCallbackBindingListener` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/context/request/DestructionCallbackBindingListener.html)
- [`WebUtils#getSessionMutex` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/util/WebUtils.html#getSessionMutex(jakarta.servlet.http.HttpSession))
- [`HttpSessionMutexListener` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/util/HttpSessionMutexListener.html)
- [`AbstractHandlerMethodAdapter` / `RequestMappingHandlerAdapter#setSynchronizeOnSession` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/servlet/mvc/method/annotation/RequestMappingHandlerAdapter.html#setSynchronizeOnSession(boolean))
- [Spring Boot: `server.servlet.session.*` properties](https://docs.spring.io/spring-boot/appendix/application-properties/index.html#appendix.application-properties.server)
- Sibling module: [request-scope-demo](../request-scope-demo/README.md)

# Singleton scope: one instance per bean definition per container

A Spring **singleton** is not the Gang of Four singleton. GoF means "one instance of this class
per ClassLoader", and the class enforces it with a private constructor and a static field. Spring
means **"one shared instance per bean definition, per container"**: the container creates the
object once, caches it under the bean's name, and hands the cached object to everyone who asks for
that name. Nothing stops the same class from having many singletons. This module makes every
constructor and lifecycle callback print, subclasses the bean factory to print the three hooks
around each singleton creation, and then shows where the cache lives, when it is filled, how it is
emptied, and the ways this goes wrong in practice.

It shows:

- **per bean definition**: two `@Bean` methods returning the same class are two singletons, and
  `getBean(Type)` then throws **`NoUniqueBeanDefinitionException`**;
- **per container**: two contexts built from the same config hold two instances, while a real
  GoF singleton returned from a `@Bean` method stays one object (the class enforces that, not Spring);
- the **registry internals**: `beforeSingletonCreation` / `afterSingletonCreation` /
  `addSingleton` around each creation, nested for dependencies, during `preInstantiateSingletons()`;
  the **`singletonLock`** is a `ReentrantLock`; a `@Lazy` singleton enters the cache on first request;
- **destruction** via **`dependentBeanMap`**: destroying one singleton destroys its dependents first,
  and every `@Bean` also depends on its `@Configuration` bean;
- **`registerSingleton(..)`**: a ready-made object with no bean definition, so **no
  `@PostConstruct`, no `BeanPostProcessor` and no `@PreDestroy`**, compared with `registerBean(..)`;
- three pitfalls: **mutable state** shared across threads (with a forced, repeatable race), a
  **prototype held by a singleton**, and **`@Configuration` full mode vs `proxyBeanMethods = false`
  / lite mode**, where the inner call creates a stray object the container never manages.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain, JUnit 5 for the tests. One extra dependency in this module's
[build.gradle.kts](build.gradle.kts): `jakarta.annotation:jakarta.annotation-api:3.0.0`, only for
`@PostConstruct` / `@PreDestroy`. `spring-context` doesn't ship the annotations, and
`CommonAnnotationBeanPostProcessor` is only registered when they are on the classpath. Version 3.0
is the Jakarta EE 11 line that Spring 7 is built against.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: eight sections, one small context each. |
| [TracingBeanFactory](src/main/java/dev/shermuhammad/ioc/support/TracingBeanFactory.java) | `DefaultListableBeanFactory` subclass that prints `beforeSingletonCreation`, `afterSingletonCreation` and `addSingleton`, indented by nesting depth. |
| [SimpleDataSource](src/main/java/dev/shermuhammad/ioc/beans/SimpleDataSource.java) | Stands in for a `DataSource`: a URL, an instance number, `@PostConstruct` and `@PreDestroy` that print. |
| [OrderRepository](src/main/java/dev/shermuhammad/ioc/beans/OrderRepository.java), [OrderService](src/main/java/dev/shermuhammad/ioc/beans/OrderService.java) | A dependency chain `orderService → orderRepository → dataSource`, for creation and destruction order. |
| [ReportGenerator](src/main/java/dev/shermuhammad/ioc/beans/ReportGenerator.java) | Declared `@Lazy`. |
| [JvmSingleton](src/main/java/dev/shermuhammad/ioc/beans/JvmSingleton.java) | A textbook GoF singleton (`INSTANCE`, private constructor). |
| [AuditClock](src/main/java/dev/shermuhammad/ioc/beans/AuditClock.java), [AuditLog](src/main/java/dev/shermuhammad/ioc/beans/AuditLog.java) | The clock records whether its `@PostConstruct` / `@PreDestroy` ran; the log gets it injected by type. |
| [GreetingService](src/main/java/dev/shermuhammad/ioc/beans/GreetingService.java) | Keeps per-call state in a field (`greet`) or on the stack (`greetSafely`). |
| [Task](src/main/java/dev/shermuhammad/ioc/beans/Task.java), [TaskRunner](src/main/java/dev/shermuhammad/ioc/beans/TaskRunner.java) | A prototype and the singleton that receives it once. |
| [Ids](src/main/java/dev/shermuhammad/ioc/beans/Ids.java) | Numbers instances per class, so the output counts objects. |
| [TwoDataSourcesConfig](src/main/java/dev/shermuhammad/ioc/config/TwoDataSourcesConfig.java) | `ordersDataSource()` and `reportsDataSource()`, both `new SimpleDataSource(..)`. |
| [PerContainerConfig](src/main/java/dev/shermuhammad/ioc/config/PerContainerConfig.java) | One data source plus `@Bean JvmSingleton jvmSingleton() { return JvmSingleton.INSTANCE; }`. |
| [LifecycleConfig](src/main/java/dev/shermuhammad/ioc/config/LifecycleConfig.java) | The chain, declared top-down with dependencies as parameters, plus the `@Lazy` report generator. |
| [TaskConfig](src/main/java/dev/shermuhammad/ioc/config/TaskConfig.java) | `@Scope("prototype") Task task()` and `TaskRunner taskRunner(Task task)`. |
| [FullConfig](src/main/java/dev/shermuhammad/ioc/config/FullConfig.java), [NoProxyConfig](src/main/java/dev/shermuhammad/ioc/config/NoProxyConfig.java), [LiteComponent](src/main/java/dev/shermuhammad/ioc/config/LiteComponent.java) | The same two `@Bean` methods (`orderRepository()` calls `dataSource()`) on a `@Configuration`, a `@Configuration(proxyBeanMethods = false)` and a `@Component`. |
| [SingletonScopeTest](src/test/java/dev/shermuhammad/ioc/SingletonScopeTest.java) | 23 tests: every section of `main`, plus `@Primary`, aliases, a parent context, `@Lazy` overridden by an eager dependent, a `BeanPostProcessor` skipping `registerSingleton`, duplicate names, and `getBean` after `close()`. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:singleton-scope-demo:run
./gradlew :01-ioc-container:singleton-scope-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0:

```

== 1. One instance per bean definition, not per class ==
  new SimpleDataSource#1(jdbc:h2:mem:orders)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:orders)
  new SimpleDataSource#2(jdbc:h2:mem:reports)
  @PostConstruct SimpleDataSource#2(jdbc:h2:mem:reports)
names for SimpleDataSource    = [ordersDataSource, reportsDataSource]
getBean(orders) twice same?   true
orders == reports?            false
instances of the class        = 2
getBean(SimpleDataSource.class) -> NoUniqueBeanDefinitionException
  message: No qualifying bean of type 'dev.shermuhammad.ioc.beans.SimpleDataSource' available: expected single matching bean but found 2: ordersDataSource,reportsDataSource
close():
  @PreDestroy    SimpleDataSource#2(jdbc:h2:mem:reports)
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:orders)

== 2. One instance per container, not per JVM ==
  new SimpleDataSource#1(jdbc:h2:mem:app)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:app)
  new SimpleDataSource#2(jdbc:h2:mem:app)
  @PostConstruct SimpleDataSource#2(jdbc:h2:mem:app)
first  context: SimpleDataSource#1(jdbc:h2:mem:app)
second context: SimpleDataSource#2(jdbc:h2:mem:app)
same SimpleDataSource?        false
same JvmSingleton?            true  (the class enforces it, not Spring)
close() both:
  @PreDestroy    SimpleDataSource#2(jdbc:h2:mem:app)
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:app)

== 3. Inside DefaultSingletonBeanRegistry ==
refresh():
  addSingleton(environment)  -> singletonObjects
  addSingleton(systemProperties)  -> singletonObjects
  addSingleton(systemEnvironment)  -> singletonObjects
  addSingleton(applicationStartup)  -> singletonObjects
  addSingleton(messageSource)  -> singletonObjects
  addSingleton(applicationEventMulticaster)  -> singletonObjects
  beforeSingletonCreation(lifecycleConfig)  inCreation=true
  afterSingletonCreation(lifecycleConfig)
  addSingleton(lifecycleConfig)  -> singletonObjects
  beforeSingletonCreation(orderService)  inCreation=true
    beforeSingletonCreation(orderRepository)  inCreation=true
      beforeSingletonCreation(dataSource)  inCreation=true
  new SimpleDataSource#1(jdbc:h2:mem:orders)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:orders)
      afterSingletonCreation(dataSource)
      addSingleton(dataSource)  -> singletonObjects
  new OrderRepository#1 using SimpleDataSource#1(jdbc:h2:mem:orders)
    afterSingletonCreation(orderRepository)
    addSingleton(orderRepository)  -> singletonObjects
  new OrderService#1
  afterSingletonCreation(orderService)
  addSingleton(orderService)  -> singletonObjects
  addSingleton(lifecycleProcessor)  -> singletonObjects
refresh() returned
singletonLock                 = ReentrantLock
containsSingleton(orderService)    = true
containsSingleton(reportGenerator) = false  (@Lazy)
getBean(ReportGenerator.class):
  beforeSingletonCreation(reportGenerator)  inCreation=true
  new ReportGenerator#1
  afterSingletonCreation(reportGenerator)
  addSingleton(reportGenerator)  -> singletonObjects
containsSingleton(reportGenerator) = true
getBean again, same?          true  (cache hit: no before/after lines)
close():
  @PreDestroy    OrderService#1
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:orders)

== 4. Destruction: dependents go first ==
  new SimpleDataSource#1(jdbc:h2:mem:orders)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:orders)
  new OrderRepository#1 using SimpleDataSource#1(jdbc:h2:mem:orders)
  new OrderService#1
getDependentBeans(dataSource)      = [orderRepository]
getDependentBeans(orderRepository) = [orderService]
getDependentBeans(lifecycleConfig) = [orderService, orderRepository, dataSource]
destroySingleton(dataSource) only:
  @PreDestroy    OrderService#1
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:orders)
containsSingleton(orderService)    = false
containsSingleton(lifecycleConfig) = true
getBean(OrderService.class) again:
  new SimpleDataSource#2(jdbc:h2:mem:orders)
  @PostConstruct SimpleDataSource#2(jdbc:h2:mem:orders)
  new OrderRepository#2 using SimpleDataSource#2(jdbc:h2:mem:orders)
  new OrderService#2
  -> OrderService#2 (rebuilt: the definition is still there)
close():
  @PreDestroy    OrderService#2
  @PreDestroy    OrderRepository#2
  @PreDestroy    SimpleDataSource#2(jdbc:h2:mem:orders)

== 5. registerSingleton(..) vs registerBean(..) ==
registerSingleton(auditClock, AuditClock#1):
  containsBean           = true
  containsBeanDefinition = false
  injected into AuditLog? true
  @PostConstruct ran?    false
  getBeanDefinition      -> NoSuchBeanDefinitionException
close():
  @PreDestroy ran?       false
registerBean(auditClock, AuditClock::new), refresh():
  @PostConstruct AuditClock#2
  @PostConstruct ran?    true
close():
  @PreDestroy    AuditClock#2

== 6. Pitfall: mutable state in a singleton ==
field version:  [alice got "Hello, bob", bob got "Hello, bob"]
local version:  [alice got "Hello, alice", bob got "Hello, bob"]

== 7. Pitfall: a prototype held by a singleton ==
  new Task#1
runner.task() twice           = Task#1, Task#1
ctx.getBean(Task.class):
  new Task#2
  -> Task#2
same runner from getBean?     true

== 8. Pitfall: inter-bean method calls in full vs lite mode ==
FullConfig:
  new SimpleDataSource#1(jdbc:h2:mem:full)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:full)
  new OrderRepository#1 using SimpleDataSource#1(jdbc:h2:mem:full)
  config class               = FullConfig$$SpringCGLIB$$0
  SimpleDataSource instances = 1
  repository uses the bean?  true  (SimpleDataSource#1(jdbc:h2:mem:full) vs SimpleDataSource#1(jdbc:h2:mem:full))
  close():
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:full)
NoProxyConfig:
  new SimpleDataSource#1(jdbc:h2:mem:no-proxy)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:no-proxy)
  new SimpleDataSource#2(jdbc:h2:mem:no-proxy)
  new OrderRepository#1 using SimpleDataSource#2(jdbc:h2:mem:no-proxy)
  config class               = NoProxyConfig
  SimpleDataSource instances = 2
  repository uses the bean?  false  (SimpleDataSource#2(jdbc:h2:mem:no-proxy) vs SimpleDataSource#1(jdbc:h2:mem:no-proxy))
  close():
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:no-proxy)
LiteComponent:
  new SimpleDataSource#1(jdbc:h2:mem:lite)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:lite)
  new SimpleDataSource#2(jdbc:h2:mem:lite)
  new OrderRepository#1 using SimpleDataSource#2(jdbc:h2:mem:lite)
  config class               = LiteComponent
  SimpleDataSource instances = 2
  repository uses the bean?  false  (SimpleDataSource#2(jdbc:h2:mem:lite) vs SimpleDataSource#1(jdbc:h2:mem:lite))
  close():
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:lite)
```

The rest of this README explains every line.

---

## 1. One instance per bean definition, not per class

```java
@Bean SimpleDataSource ordersDataSource()  { return new SimpleDataSource("jdbc:h2:mem:orders"); }
@Bean SimpleDataSource reportsDataSource() { return new SimpleDataSource("jdbc:h2:mem:reports"); }
```

```
names for SimpleDataSource    = [ordersDataSource, reportsDataSource]
getBean(orders) twice same?   true
orders == reports?            false
instances of the class        = 2
getBean(SimpleDataSource.class) -> NoUniqueBeanDefinitionException
```

The scope belongs to the **bean definition**, not to the class. Each `@Bean` method becomes its
own `BeanDefinition` (here both have scope `""`, which `AbstractBeanDefinition.isSingleton()`
treats as singleton), and the container caches **one object per bean name**. Two definitions, two
cached objects, two constructor calls. Asking by name is a plain cache lookup, so it always
returns the same object.

Asking by **type** is a different operation. `getBean(SimpleDataSource.class)` first resolves the
type to bean names (`getBeanNamesForType`), finds two, and, with no `@Primary`, no `@Fallback`
(6.2+) and no priority to break the tie, throws `NoUniqueBeanDefinitionException`. The exception
has nothing to do with scope: two prototypes of one type would fail the same way. The test
`primaryMakesGetBeanByTypeWorkButBothSingletonsStillExist` shows that `@Primary` picks a winner but
**both** singletons are still created and live in the cache.

An **alias** is not a new definition, so it's not a new singleton either
(`anAliasIsTheSameSingletonNotANewOne`): aliases resolve to the canonical name before the cache
is consulted.

Note the order on `close()`: `reports` before `orders`, the reverse of creation. Section 4 explains
why.

## 2. One instance per container, not per JVM

```
first  context: SimpleDataSource#1(jdbc:h2:mem:app)
second context: SimpleDataSource#2(jdbc:h2:mem:app)
same SimpleDataSource?        false
same JvmSingleton?            true  (the class enforces it, not Spring)
```

Each `ApplicationContext` has its own `DefaultListableBeanFactory`, and each factory has its own
cache. Same config class, same JVM, same ClassLoader: two objects. That's the normal situation in
tests (every distinct test context configuration gets its own context) and in older Spring MVC
setups with a root and a servlet context.

The `JvmSingleton` line shows the other direction. Spring calls `jvmSingleton()` once per context
and caches whatever it returns. Both calls return `JvmSingleton.INSTANCE`, so both caches hold the
same object. Spring didn't make it unique; the class did. Spring's guarantee is only "this name
maps to one object in this container".

A **child** context is different: it doesn't create its own copy, because `getBean` in the child
falls back to the parent when the child has no definition
(`aChildContextSeesTheParentSingletonInsteadOfCreatingItsOwn`). See
[hierarchical-bean-factory-demo](../hierarchical-bean-factory-demo).

## 3. Inside `DefaultSingletonBeanRegistry`

The cache is a field of
[`DefaultSingletonBeanRegistry`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.html),
the base class of every Spring bean factory:

```
SimpleAliasRegistry
└── DefaultSingletonBeanRegistry        singletonObjects, singletonLock, dependentBeanMap, disposableBeans
    └── FactoryBeanRegistrySupport
        └── AbstractBeanFactory         getBean → doGetBean
            └── AbstractAutowireCapableBeanFactory   createBean → doCreateBean
                └── DefaultListableBeanFactory       preInstantiateSingletons
```

The main fields, from `javap -p` on `spring-beans-7.1.0.jar`:

| Field | What it holds |
|---|---|
| `singletonObjects` (`Map<String, Object>`) | The finished singletons. This is "the cache". |
| `earlySingletonObjects`, `singletonFactories` | Half-built singletons, for circular references (see [circular-dependency-demo](../circular-dependency-demo)). |
| `registeredSingletons` | Names in registration order. |
| `singletonsCurrentlyInCreation` | What `beforeSingletonCreation` adds to and `afterSingletonCreation` removes from. |
| `singletonLock` (`Lock`, a `ReentrantLock`) | Guards creation. |
| `disposableBeans` | `DisposableBean` adapters, in registration order. |
| `dependentBeanMap`, `dependenciesForBeanMap` | Who depends on whom, in both directions. |

### What `getBean("orderService")` does for a singleton

1. `AbstractBeanFactory.doGetBean` turns aliases into the canonical name and calls
   `getSingleton(name)`: a lock-free read of `singletonObjects` (then the early-reference maps).
   A hit returns at once. That's the line `getBean again, same? true` with **no** trace lines.
2. On a miss, it merges the definition, creates the `@DependsOn` beans, and for scope singleton
   calls `getSingleton(name, () -> createBean(name, mbd, args))`.
3. `getSingleton(name, factory)` takes the **`singletonLock`**, checks `singletonObjects` again,
   then calls **`beforeSingletonCreation(name)`**. That adds the name to
   `singletonsCurrentlyInCreation` (hence `inCreation=true` in the trace) and throws
   `BeanCurrentlyInCreationException` if it was already there. That's how an unresolvable cycle is
   detected.
4. It calls the factory. `createBean` → `doCreateBean` instantiates, populates, runs
   `BeanPostProcessor`s and init callbacks (the `@PostConstruct` line appears **inside** the
   before/after pair), and registers a destroy adapter.
5. **`afterSingletonCreation(name)`** removes the name from the in-creation set, and
   **`addSingleton(name, object)`** puts the object into `singletonObjects` (and adds the name to
   `registeredSingletons`, removing any early reference).

The trace shows the nesting:

```
  beforeSingletonCreation(orderService)  inCreation=true
    beforeSingletonCreation(orderRepository)  inCreation=true
      beforeSingletonCreation(dataSource)  inCreation=true
  new SimpleDataSource#1(jdbc:h2:mem:orders)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:orders)
      afterSingletonCreation(dataSource)
      addSingleton(dataSource)  -> singletonObjects
  new OrderRepository#1 using SimpleDataSource#1(jdbc:h2:mem:orders)
    afterSingletonCreation(orderRepository)
    ...
```

`orderService` is declared first, so `preInstantiateSingletons()` asks for it first. Resolving
its `OrderRepository` parameter calls `getBean("orderRepository")` from **inside** the creation of
`orderService`, which calls `getBean("dataSource")`. The innermost bean is finished and cached
first. The same thread re-enters `singletonLock` for each nested bean, which is why it must be
reentrant.

### About the lock (version-dependent)

Up to 6.1, `getSingleton(name, factory)` was a `synchronized (this.singletonObjects)` block.
Since **6.2** it uses `singletonLock`, a `ReentrantLock`, to support **background bean
bootstrapping** (`@Bean(bootstrap = BACKGROUND)`): it calls `tryLock()` first, and a thread that
isn't allowed to hold the lock, or can't get it, may fall back to "lenient" creation with a second
lock (`lenientCreationLock`) so that background threads don't deadlock against the main one. The
bytecode in 7.1.0 shows exactly that: `isCurrentThreadAllowedToHoldSingletonLock()`, then
`singletonLock.tryLock()`, then `lenientCreationLock`. The demo reads the field by reflection
(`singletonLock = ReentrantLock`); it's package-private, an implementation detail, not API.
`getSingletonMutex()` still exists for subclasses that need to synchronize with the registry.

### Eager vs lazy

Everything above `refresh() returned` happened inside `refresh()`. Its last step,
`finishBeanFactoryInitialization`, calls `DefaultListableBeanFactory.preInstantiateSingletons()`,
which loops over the bean definition names and calls `getBean` for each definition that is **not
abstract, singleton and not lazy-init**. `reportGenerator` is `@Lazy`, so
`containsSingleton(reportGenerator) = false` until the first `getBean`, which runs exactly the
same three hooks. The rules and traps are in
[eager-vs-lazy-initialization-demo](../eager-vs-lazy-initialization-demo); one worth repeating:
`@Lazy` is **ignored** when an eager singleton injects the bean
(`lazyIsIgnoredWhenAnEagerBeanInjectsIt`), because the eager bean's creation calls `getBean` on
it.

### The `addSingleton` lines without a "before"

```
  addSingleton(environment)  -> singletonObjects
  addSingleton(systemProperties)  -> singletonObjects
  ...
  addSingleton(messageSource)  -> singletonObjects
```

These objects were put into the cache by `registerSingleton(..)` (the context does it in
`prepareBeanFactory`, `initMessageSource` and friends). `registerSingleton` goes straight to
`addSingleton`: no `beforeSingletonCreation`, no `createBean`. That's section 5.

## 4. Destruction: dependents go first

```
getDependentBeans(dataSource)      = [orderRepository]
getDependentBeans(orderRepository) = [orderService]
getDependentBeans(lifecycleConfig) = [orderService, orderRepository, dataSource]
destroySingleton(dataSource) only:
  @PreDestroy    OrderService#1
  @PreDestroy    OrderRepository#1
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:orders)
containsSingleton(orderService)    = false
containsSingleton(lifecycleConfig) = true
```

Whenever the container injects bean B into bean A, it calls `registerDependentBean(B, A)`, which
fills `dependentBeanMap` (B → {A}) and `dependenciesForBeanMap` (A → {B}). And at the end of
`doCreateBean`, `registerDisposableBeanIfNecessary` wraps any bean with a destroy callback
(`@PreDestroy`, `DisposableBean`, `AutoCloseable`/inferred `close()`, a declared destroy method) in a
**`DisposableBeanAdapter`** and stores it in `disposableBeans`.

`destroySingleton(name)` removes the object from the caches and then calls `destroyBean`, which
**first destroys every bean in `dependentBeanMap.get(name)`, recursively**, then runs the bean's
own adapter. That's why destroying only `dataSource` took `orderService` and `orderRepository`
with it: a dependent must never outlive what it uses.

`ctx.close()` calls `destroySingletons()`, which walks `disposableBeans` in **reverse registration
order** and calls `destroySingleton` for each. Adapters are registered when a bean is *finished*,
so dependencies are usually registered before their dependents and reverse order alone would
already be right. `dependentBeanMap` is what makes it right when registration order lies, for
example with `@DependsOn` (see [depends-on-demo](../depends-on-demo)) or beans created out of
order. Destroying a single bean on its own, as here, is the case where you can only see
`dependentBeanMap` at work.

Two details the docs don't spell out:

- **Every `@Bean` depends on its `@Configuration` bean** (the "factory bean" whose method produces
  it), so `lifecycleConfig` lists all three and is destroyed after them.
- **A destroyed singleton isn't gone for good.** The definition stays, so the next `getBean`
  creates a fresh `OrderService#2` with a fresh chain. Only `close()` stops that: after it, the
  context refuses `getBean` with `IllegalStateException: ... has been closed already`
  (`afterCloseTheContextRefusesGetBean`).

Inner-method calls in a full `@Configuration` are recorded too
(`innerMethodCallInFullModeIsAlsoRecordedAsADependency`): the CGLIB interceptor calls
`registerDependentBean` for `dataSource` → `orderRepository`.

## 5. `registerSingleton(..)` vs `registerBean(..)`

```java
var manual = new AuditClock();
ctx.getBeanFactory().registerSingleton("auditClock", manual);
ctx.registerBean(AuditLog.class);
ctx.refresh();
```

```
registerSingleton(auditClock, AuditClock#1):
  containsBean           = true
  containsBeanDefinition = false
  injected into AuditLog? true
  @PostConstruct ran?    false
  getBeanDefinition      -> NoSuchBeanDefinitionException
close():
  @PreDestroy ran?       false
registerBean(auditClock, AuditClock::new), refresh():
  @PostConstruct AuditClock#2
  @PostConstruct ran?    true
close():
  @PreDestroy    AuditClock#2
```

`SingletonBeanRegistry.registerSingleton(name, object)` says: here is a **finished object**, put it
in the cache under this name. It takes `singletonLock`, checks the name isn't taken
(`IllegalStateException` otherwise, see `registerSingletonWithAnExistingNameFails`) and calls
`addSingleton`. `DefaultListableBeanFactory` also adds the name to its `manualSingletonNames`, which
is why the object is found **by type** and injected into `AuditLog`.

What it never does is call `createBean`. Everything Spring does *to* a bean happens in
`doCreateBean`: instantiation, `populateBean` (autowiring), `initializeBean` (`Aware` callbacks,
`BeanPostProcessor.postProcessBeforeInitialization`, init methods,
`postProcessAfterInitialization`) and `registerDisposableBeanIfNecessary`. `@PostConstruct` is
not run by the container directly; it is run by **`CommonAnnotationBeanPostProcessor`** (via
`InitDestroyAnnotationBeanPostProcessor.postProcessBeforeInitialization`) inside
`initializeBean`. So with `registerSingleton`:

- no `@PostConstruct`, `afterPropertiesSet` or init method;
- no `@Autowired` field or setter injection into the object;
- **no `BeanPostProcessor` at all**, so no AOP proxy, no `@Transactional`, no `@Async`
  (`registerSingletonIsNotPassedThroughBeanPostProcessors`);
- **no `@PreDestroy` either**: no adapter goes into `disposableBeans`, so `close()` doesn't know
  the object needs cleaning up. The caller that created it owns its lifecycle.

It's not about timing. `registerSingletonAfterRefreshIsStillNotInitialized` registers after
`refresh()`, when the post-processors exist, and `@PostConstruct` still doesn't run: no code path
from `registerSingleton` leads to them.

`GenericApplicationContext.registerBean(name, type, supplier)` is the opposite: it registers a
**bean definition** whose instance supplier is your lambda. The container still calls `createBean`,
so the object gets the full lifecycle, including destruction. Use `registerSingleton` for objects
that already exist and are managed elsewhere (the context's own `environment`,
`systemProperties`; a test double); use `registerBean` (or `@Bean`) when Spring should manage it.

## 6. Pitfall: mutable state in a singleton

```java
public String greet(String user, Runnable betweenSetAndRead) {
    currentUser = user;          // a field: shared by every thread
    betweenSetAndRead.run();
    return "Hello, " + currentUser;
}
```

```
field version:  [alice got "Hello, bob", bob got "Hello, bob"]
local version:  [alice got "Hello, alice", bob got "Hello, bob"]
```

The container shares one object with every caller, on every thread, and adds **no
synchronization** around your methods. The `singletonLock` from section 3 protects *creation*
only. `App.interleave` uses two latches to force the bad ordering (alice sets, bob sets, alice
reads), so the race shows on every run instead of once a week in production. Alice is greeted as
Bob.

The fix is the usual one: keep per-call data in local variables or parameters, make fields
`final` and immutable, or use thread-safe types when state really is shared (counters, caches).
Per-request state belongs in a narrower scope (`request`, `session`) or in the call itself.
Typical real bugs: a `SimpleDateFormat` field, a "current user" or "current request" field on a
`@Service`, a non-concurrent `HashMap` used as a cache.

## 7. Pitfall: a prototype held by a singleton

```
  new Task#1
runner.task() twice           = Task#1, Task#1
ctx.getBean(Task.class):
  new Task#2
  -> Task#2
```

`TaskRunner` is created once, so its constructor runs once, so the container resolves its `Task`
dependency once. The prototype definition is honoured (every `getBean(Task.class)` creates a new
`Task`), but nobody asks again for the runner. The scope of the **holder** decides how often the
dependency is resolved. The ways to ask again (`ObjectProvider`, `@Lookup`, scoped proxies) are in
[lookup-method-injection-demo](../lookup-method-injection-demo).

## 8. Pitfall: inter-bean method calls in full vs lite mode

```java
@Bean SimpleDataSource dataSource()      { return new SimpleDataSource(".."); }
@Bean OrderRepository  orderRepository() { return new OrderRepository(dataSource()); }
```

| | `FullConfig` (`@Configuration`) | `NoProxyConfig` (`proxyBeanMethods = false`) | `LiteComponent` (`@Component`) |
|---|---|---|---|
| config class | `FullConfig$$SpringCGLIB$$0` | `NoProxyConfig` | `LiteComponent` |
| `SimpleDataSource` instances | 1 | 2 | 2 |
| repository uses the bean? | true | false | false |

In **full mode**, `ConfigurationClassPostProcessor` replaces the class with a CGLIB subclass whose
`BeanMethodInterceptor` intercepts every `@Bean` method. When `orderRepository()` calls
`dataSource()`, the interceptor sees that this isn't the container itself invoking the factory
method, and returns `beanFactory.getBean("dataSource")` instead of running the body. Result: one
instance, and Java code that *looks* like `new` twice keeps singleton semantics.

In **lite mode** (no proxy: `proxyBeanMethods = false`, or `@Bean` methods on a `@Component` or a
plain class), `dataSource()` is an ordinary Java call. The trap is in the output:

```
  new SimpleDataSource#1(jdbc:h2:mem:no-proxy)
  @PostConstruct SimpleDataSource#1(jdbc:h2:mem:no-proxy)
  new SimpleDataSource#2(jdbc:h2:mem:no-proxy)
  new OrderRepository#1 using SimpleDataSource#2(jdbc:h2:mem:no-proxy)
  ...
  @PreDestroy    SimpleDataSource#1(jdbc:h2:mem:no-proxy)
```

`SimpleDataSource#2` is the one the repository actually uses, and it **never got `@PostConstruct`
or `@PreDestroy`**: the container doesn't know it exists. With a real connection pool that means
a second pool that is never initialized properly and never closed. In lite mode, pass
dependencies as **method parameters** (`orderRepository(SimpleDataSource ds)`), as
`LifecycleConfig` does; that works the same in both modes and is what Spring Boot's
auto-configurations do, which is why they are almost all `proxyBeanMethods = false` (no CGLIB
at startup, friendlier to GraalVM native images).

---

## Summary

| Situation | Result |
|---|---|
| Two `@Bean` methods, same class | Two singletons, one per name |
| `getBean(Type)` with two candidates | `NoUniqueBeanDefinitionException`, unless `@Primary` / `@Fallback` / priority picks one |
| An alias | Same singleton |
| Same config in two contexts | Two instances |
| Child context, definition only in parent | Parent's instance |
| `getBean` on a cached singleton | Lock-free read of `singletonObjects`, no hooks |
| First creation | `singletonLock` → `beforeSingletonCreation` → `createBean` → `afterSingletonCreation` → `addSingleton` |
| `@Lazy` singleton | Created on first request, or earlier if an eager bean injects it |
| `destroySingleton(name)` | Dependents (`dependentBeanMap`) first, then the bean; definition stays |
| `close()` | `disposableBeans` in reverse order, each with its dependents first |
| `registerSingleton(name, obj)` | Cached as is: no definition, no BPPs, no `@PostConstruct`, no `@PreDestroy` |
| `registerBean(name, type, supplier)` | A definition: full lifecycle |
| Inner `@Bean` call, full mode | The container's singleton |
| Inner `@Bean` call, lite mode | A plain `new`: an extra, unmanaged object |

## Answers to the check questions

**1. Two `@Bean` methods both return `new DataSource(..)`. How many singletons, and what does
`getBean(DataSource.class)` do?** Two, because there are two bean definitions; scope is per
definition, not per class. `getBean(DataSource.class)` throws `NoUniqueBeanDefinitionException`
("expected single matching bean but found 2"). `getBean("ordersDataSource")` works. Marking one
`@Primary` (or the other `@Fallback`, 6.2+) makes the by-type call return that one, but both are
still created. A by-type **injection point** of one `DataSource` also fails at startup, unless a
`@Qualifier`, `@Primary`, or a parameter/field name equal to a bean name decides. (The name match
on constructor or `@Bean` parameters needs the `-parameters` compiler flag since 6.1.)
`List<DataSource>` / `Map<String, DataSource>` injection gets both.

**2. Why isn't an object passed to `registerSingleton` affected by `@PostConstruct`?** Because
`@PostConstruct` is not a container feature but a `BeanPostProcessor` feature
(`CommonAnnotationBeanPostProcessor`), and post-processors only run inside `createBean` →
`initializeBean`. `registerSingleton` has no bean definition and never calls `createBean`; it
just stores the object with `addSingleton`. Section 5 shows it holds after `refresh()` too, and
that the same applies to `@PreDestroy`, autowiring and AOP proxies.

## Corrections and additions to the lesson

Everything the lesson claimed held up when run on 7.1.0. These refine it:

- **Destruction order**: "reverse dependency order" is right, but it comes from two mechanisms.
  `close()` walks `disposableBeans` in reverse registration order, and each `destroySingleton`
  destroys its `dependentBeanMap` dependents first. `@Bean` beans also depend on their
  `@Configuration` bean.
- **`registerSingleton`** skips **`@PreDestroy`** as well, not only `@PostConstruct` and BPPs, and
  it's not a timing issue: registering after `refresh()` changes nothing.
- **The lock**: since 6.2 `getSingleton(name, factory)` uses `singletonLock.tryLock()` with a
  "lenient" fallback lock for background bootstrapping, so it's not just a `ReentrantLock`
  replacing `synchronized`.
- **`@Lazy`** only means "not pre-instantiated"; an eager bean that injects it creates it during
  `refresh()` anyway.
- **Lite mode** doesn't only create a second object; that object gets **no lifecycle callbacks**
  and is never destroyed.

## Pitfalls (beyond the docs)

- **"Singleton" does not mean thread-safe.** The container synchronizes creation, never your
  methods. Stateless or immutable singletons are the design Spring assumes.
- **Tests multiply singletons.** Each distinct test context configuration (`@MockitoBean`,
  `@TestPropertySource`, different profiles) gets its own context and its own singletons. A
  "singleton" that opens a port or a pool will open it once per cached context.
- **Static state in a bean is per JVM, not per container.** Two contexts share a `static` field
  even though they have different instances. Don't store container-scoped data in statics.
- **`registerSingleton` objects aren't proxied.** If you register a service that has
  `@Transactional` methods this way, the annotations are silently dead.
- **Self-invocation.** A singleton calling its own `@Transactional` / `@Async` method uses `this`,
  not the proxy that the container cached. Same root cause as lite mode: plain Java calls bypass
  the container.
- **Spring Boot** doesn't change singleton semantics. It does change defaults around them:
  `spring.main.lazy-initialization=true` makes every definition lazy, almost all
  auto-configurations use `proxyBeanMethods = false`, and Boot's `SpringApplication` registers a
  shutdown hook so `close()` (and with it `@PreDestroy`) runs on JVM exit. In a plain-Framework
  app that's `ctx.registerShutdownHook()`.

## Things to try

1. **`@Fallback` instead of `@Primary`.** Put `@Fallback` on `reportsDataSource()` in
   `TwoDataSourcesConfig`. Predict which object `getBean(SimpleDataSource.class)` returns and how
   many constructor lines appear. Then put `@Fallback` on both and predict again.
2. **Catch the cycle check.** Add two `@Bean` methods that need each other as parameters. Predict
   which hook in `TracingBeanFactory` is the last one printed and what exception `refresh()` throws.
   Then make one of them `@Lazy` at the injection point and predict the trace.
3. **`registerSingleton` with an `AutoCloseable`.** Make `AuditClock` implement `AutoCloseable` and
   register it with `registerSingleton`. Predict whether `close()` is called when the context
   closes. Then check `DefaultSingletonBeanRegistry.registerDisposableBean(..)` and use it to make
   the container clean it up.
4. **Destruction order without injection.** Remove the `OrderRepository` parameter from
   `orderService(..)` and add `@DependsOn("orderRepository")` instead, keeping the declaration
   order. Predict the `getDependentBeans` lines and the destroy order. Then remove `@DependsOn` too.
5. **A real race.** Remove the latches: call `service.greet(..)` from 100 tasks on a thread pool
   with a no-op hook and count wrong greetings. Run it a few times. Why is the forced version a
   better test, and why does the bug usually hide on a laptop?

## References

- [Bean Scopes: The Singleton Scope](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-singleton)
- [Singleton Beans with Prototype-bean Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-sing-prot-interaction)
- [Basic Concepts: `@Configuration` classes with or without local calls between `@Bean` methods](https://docs.spring.io/spring-framework/reference/core/beans/java/basic-concepts.html)
- [Using the `@Bean` Annotation: lifecycle callbacks](https://docs.spring.io/spring-framework/reference/core/beans/java/bean-annotation.html)
- [Background Initialization (6.2+)](https://docs.spring.io/spring-framework/reference/core/beans/java/composing-configuration-classes.html#beans-java-startup-background)
- [`DefaultSingletonBeanRegistry` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.html)
- [`SingletonBeanRegistry` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/SingletonBeanRegistry.html)
- [`DefaultListableBeanFactory.preInstantiateSingletons()` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultListableBeanFactory.html#preInstantiateSingletons())
- [`GenericApplicationContext.registerBean` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/support/GenericApplicationContext.html)
- [`CommonAnnotationBeanPostProcessor` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/CommonAnnotationBeanPostProcessor.html)
- [`Configuration#proxyBeanMethods` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/Configuration.html#proxyBeanMethods())

# Eager vs Lazy Initialization: when Spring creates your singletons, and when you find out they're broken

The short version: **Spring only knows *how* to build a bean (its definition) until something asks
for it. A bare bean factory builds a singleton on the first `getBean`. An `ApplicationContext`
asks for every non-lazy singleton itself at the end of `refresh()`, so a broken bean fails the
startup instead of the first request.** This module makes each constructor and lifecycle callback
print when it runs, and then shows the same broken beans failing at startup when eager and on
first use when lazy. It also shows the second half of the docs section: when bean A depends on
bean B, B is **completely** configured (injected, initialized, post-processed) before A gets it.

It shows:

- that a bare **`DefaultListableBeanFactory`** is lazy, and that **`preInstantiateSingletons()`**
  is the one call that makes it eager;
- that an **`ApplicationContext`** creates every singleton during **`refresh()`**, dependencies
  first, so later `getBean` calls create nothing;
- that a bean with a **missing property** or a **reference to a bean that doesn't exist** fails
  `refresh()` when eager, but only fails on **first `getBean`** when lazy;
- how "lazy by default" works (a `BeanFactoryPostProcessor` that flips `lazyInit`, which is what
  Spring Boot's `spring.main.lazy-initialization=true` does), and that **`@Lazy(false)`** opts out;
- the trap: a **`@Lazy` bean that an eager bean needs is created at startup anyway**;
- that **`@Lazy` on the injection point** keeps it lazy by injecting a proxy;
- that a collaborator goes through its **whole lifecycle** before it's injected.

The reference docs explain this with XML examples. This module uses annotation and programmatic
config only; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests. No extra dependencies: the `@Lazy` proxy
in section 7 uses `spring-aop`, which `spring-context` already pulls in.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: builds one small factory or context per scenario and prints when each bean is created, or where it fails. |
| [Log](src/main/java/dev/shermuhammad/ioc/Log.java) | Prints an event and remembers it, so the tests can assert the order. |
| [Engine](src/main/java/dev/shermuhammad/ioc/beans/basic/Engine.java), [Car](src/main/java/dev/shermuhammad/ioc/beans/basic/Car.java) | Two plain beans; `Car` needs `Engine` through its constructor. |
| [StartupCheck](src/main/java/dev/shermuhammad/ioc/beans/basic/StartupCheck.java) | Marked `@Lazy(false)`: must stay eager when everything else is lazy. |
| [ReportClient](src/main/java/dev/shermuhammad/ioc/beans/broken/ReportClient.java) | Throws in its constructor when the `report.url` property isn't set. |
| [InvoiceService](src/main/java/dev/shermuhammad/ioc/beans/broken/InvoiceService.java), [TaxCalculator](src/main/java/dev/shermuhammad/ioc/beans/broken/TaxCalculator.java) | `InvoiceService` needs a `TaxCalculator`, and no bean of that type exists. |
| [LazyCache](src/main/java/dev/shermuhammad/ioc/beans/lazy/LazyCache.java), [Warmup](src/main/java/dev/shermuhammad/ioc/beans/lazy/Warmup.java) | A `@Lazy` bean and an eager bean that needs it (the trap). |
| [HeavyIndex](src/main/java/dev/shermuhammad/ioc/beans/lazy/HeavyIndex.java), [SearchPage](src/main/java/dev/shermuhammad/ioc/beans/lazy/SearchPage.java) | The same shape, but `SearchPage` puts `@Lazy` on its constructor parameter. |
| [Warehouse](src/main/java/dev/shermuhammad/ioc/beans/ready/Warehouse.java), [Shop](src/main/java/dev/shermuhammad/ioc/beans/ready/Shop.java) | The docs' "bean B" and "bean A": `Warehouse` has a property, `afterPropertiesSet()` and an init method; `Shop` checks that it arrives finished. |
| [LazyByDefault](src/main/java/dev/shermuhammad/ioc/bfpp/LazyByDefault.java) | A `BeanFactoryPostProcessor` that marks every bean lazy unless its definition already decided. |
| [LifecycleLogger](src/main/java/dev/shermuhammad/ioc/bpp/LifecycleLogger.java) | A `BeanPostProcessor` that prints its before/after-init steps for section 8. |
| [EagerVsLazyInitializationTest](src/test/java/dev/shermuhammad/ioc/EagerVsLazyInitializationTest.java) | 12 tests: every scenario of `main`, plus a prototype bean, which is never pre-instantiated. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:eager-vs-lazy-initialization-demo:run
./gradlew :01-ioc-container:eager-vs-lazy-initialization-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 (standard output only;
Spring's own `WARNING: Exception encountered during context initialization` lines go to
standard error):

```
== 1. A bare DefaultListableBeanFactory is lazy ==
registered 'engine', nothing created yet
calling getBean("engine"):
  Engine() created
-- same definition, then preInstantiateSingletons():
  Engine() created

== 2. An ApplicationContext pre-instantiates singletons in refresh() ==
refresh() start
  Engine() created
  Car(Engine) created
refresh() done
getBean(car) created new objects: false

== 3. A bean with a missing property ==
-- eager (default):
  ReportClient(url="") called
refresh()   FAILED: BeanCreationException
  root cause: IllegalStateException: report.url is not set
-- lazy:
refresh()   OK
  ReportClient(url="") called
getBean(..) FAILED: BeanCreationException
  root cause: IllegalStateException: report.url is not set

== 4. A reference to a bean that does not exist ==
-- eager (default):
refresh()   FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: No qualifying bean of type 'dev.shermuhammad.ioc.beans.broken.TaxCalculator' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}
-- lazy:
refresh()   OK
getBean(..) FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: No qualifying bean of type 'dev.shermuhammad.ioc.beans.broken.TaxCalculator' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}

== 5. Lazy by default (what spring.main.lazy-initialization=true does) ==
refresh() start
  StartupCheck() created (marked @Lazy(false))
refresh() done
calling getBean(Car.class):
  Engine() created
  Car(Engine) created

== 6. Trap: an eager bean pulls a lazy bean in at startup ==
refresh() start
  LazyCache() created (marked @Lazy)
  Warmup(LazyCache) created
refresh() done
lazyCache is marked lazy: true

== 7. @Lazy on the injection point keeps it lazy ==
refresh() start
  SearchPage(@Lazy HeavyIndex) created, got HeavyIndex$$SpringCGLIB$$0
refresh() done
page.getIndex() is a proxy: true
calling page.getIndex().size():
  HeavyIndex() created (marked @Lazy)
size = 42

== 8. A collaborator is fully configured before it is injected ==
  Shop() constructed
  Warehouse() constructed
  Warehouse.setName(central)
  BPP before-init: warehouse
  Warehouse.afterPropertiesSet()
  Warehouse.open()               (init method)
  BPP after-init:  warehouse
  Shop.setWarehouse(..) injected, warehouse.isOpen() = true
  BPP before-init: shop
  BPP after-init:  shop
shop saw an open warehouse: true
```

The rest of this README explains every line.

---

## 1. Definitions first, objects later

A bean definition is a recipe: a class (or factory method), constructor arguments, properties,
scope, init method, and a `lazyInit` flag. Registering it creates nothing. The object is made the
first time someone calls `getBean` for it, and that call is where everything in the recipe is
actually tried: the constructor runs, dependencies are looked up, values are converted, init
methods run. **That is the only moment a broken recipe can fail.**

So the question in this docs section isn't *whether* Spring finds the problem, but *when*:

| Who calls `getBean` first | When a broken singleton fails |
|---|---|
| your code (lazy) | on first use, maybe hours after startup |
| the container itself, at the end of `refresh()` (eager, the default) | during startup; the context never starts |

The docs' trade-off follows: eager costs startup time and memory for beans you may never use, and
buys you "a context that started is a context whose singletons could all be built".

### Where the eager step lives

```
AbstractApplicationContext.refresh()
 ├─ invokeBeanFactoryPostProcessors(..)   recipes can still change  (section 5 hooks in here)
 ├─ registerBeanPostProcessors(..)        BPPs are created first (they're beans too)
 ├─ ...
 └─ finishBeanFactoryInitialization(..)
     └─ beanFactory.preInstantiateSingletons()
         ├─ for each bean name, in registration order:
         │    skip if abstract, not singleton, or lazyInit = true
         │    getBean(name)                    ← the same call your code would make
         └─ then SmartInitializingSingleton.afterSingletonsInstantiated() on every such bean
```

`preInstantiateSingletons()` is declared on `ConfigurableListableBeanFactory`. Nothing about the
factory itself is eager; the context simply calls this one method for you.

## 2. A bare factory is lazy

```java
var bf = new DefaultListableBeanFactory();
bf.registerBeanDefinition("engine", new RootBeanDefinition(Engine.class));
System.out.println("registered 'engine', nothing created yet");
bf.getBean("engine");
```

```
registered 'engine', nothing created yet
calling getBean("engine"):
  Engine() created
```

Nothing prints between registering and `getBean`: the factory has only the recipe. The second
factory calls `bf2.preInstantiateSingletons()` and gets the same `Engine() created` line without
any `getBean` of its own. That's the whole difference between "a BeanFactory" and "an
ApplicationContext" for this topic: one method call.

## 3. An ApplicationContext is eager

```java
ctx.registerBean("car", Car.class);       // registered first, but needs engine
ctx.registerBean("engine", Engine.class);
ctx.refresh();
```

```
refresh() start
  Engine() created
  Car(Engine) created
refresh() done
getBean(car) created new objects: false
```

Both lines appear **between** `refresh() start` and `refresh() done`. Note the order:
`preInstantiateSingletons()` walks the names in registration order, so it asks for `car` first.
Creating `car` needs an `Engine`, so the constructor resolver calls `getBean("engine")`, which
builds the engine completely, and only then calls `new Car(engine)`. When the loop reaches
`engine`, it's already in the singleton cache and nothing happens. After `refresh()`, `getBean`
is just a cache lookup, which is why the last line is `false`.

## 4. A broken bean: startup vs first use

### a) A missing property

[ReportClient](src/main/java/dev/shermuhammad/ioc/beans/broken/ReportClient.java) takes
`@Value("${report.url:}")` and throws if it's blank. No property source defines `report.url`, so
the default (empty) is used. (In a plain context without a `PropertySourcesPlaceholderConfigurer`,
placeholders are resolved leniently against the `Environment`; see
[dependency-resolution-demo](../dependency-resolution-demo/README.md).)

```
-- eager (default):
  ReportClient(url="") called
refresh()   FAILED: BeanCreationException
  root cause: IllegalStateException: report.url is not set
-- lazy:
refresh()   OK
  ReportClient(url="") called
getBean(..) FAILED: BeanCreationException
  root cause: IllegalStateException: report.url is not set
```

Same class, same configuration, same exception. The only thing `bd.setLazyInit(true)` changed is
**who calls the constructor first**: in the lazy case the constructor line moves below
`refresh()   OK`. When eager creation fails, `refresh()` destroys the singletons it already built,
logs the `WARNING ... cancelling refresh attempt` line on standard error, and rethrows. You get no
half-started context.

### b) A reference to a bean that doesn't exist

[InvoiceService](src/main/java/dev/shermuhammad/ioc/beans/broken/InvoiceService.java) needs a
`TaxCalculator`, and there's none.

```
-- eager (default):
refresh()   FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: No qualifying bean of type '...TaxCalculator' available: ...
-- lazy:
refresh()   OK
getBean(..) FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: ...
```

**A correction to the docs' wording.** The docs say Spring "detects configuration problems, such
as references to non-existent beans ... at container load-time". It doesn't check them when it
*loads* the definitions: a definition only stores "the constructor needs a `TaxCalculator`", and
nobody looks for one until `invoiceService` is being created. The lazy case proves it: `refresh()`
succeeds with a dangling reference. It only *feels* like load-time because eager creation happens
inside `refresh()`. The wrapper `UnsatisfiedDependencyException` names the bean and the parameter
being injected; the root cause names the type that's missing.

## 5. Lazy by default

Marking beans one by one is rare. What people actually flip is a global switch:

| How | Scope |
|---|---|
| `@Lazy` on a `@Component` class or a `@Bean` method | that bean |
| `@Lazy` on a `@Configuration` class | every `@Bean` method in it |
| `@ComponentScan(lazyInit = true)` | every component that scan finds |
| `spring.main.lazy-initialization=true` (Spring Boot) | every bean, through a `BeanFactoryPostProcessor` |

[LazyByDefault](src/main/java/dev/shermuhammad/ioc/bfpp/LazyByDefault.java) is a simplified
version of the last one (Boot's is `LazyInitializationBeanFactoryPostProcessor`):

```java
if (beanFactory.getBeanDefinition(name) instanceof AbstractBeanDefinition bd
        && bd.getLazyInit() == null) {        // null = nobody decided; @Lazy(false) sets FALSE
    bd.setLazyInit(true);
}
```

```
refresh() start
  StartupCheck() created (marked @Lazy(false))
refresh() done
calling getBean(Car.class):
  Engine() created
  Car(Engine) created
```

It works because it's a `BeanFactoryPostProcessor`: it edits the recipes in
`invokeBeanFactoryPostProcessors`, before `preInstantiateSingletons()` reads the flag. Two details:

- `lazyInit` is a **`Boolean`**, not a `boolean`. `AbstractBeanDefinition.getLazyInit()` returns
  `null` when nothing set it, while `isLazyInit()` turns that into `false`. That three-state flag
  is what lets an explicit `@Lazy(false)` (`StartupCheck`) survive a global "lazy by default".
- Boot's version also skips bean types you list through `LazyInitializationExcludeFilter` beans.
  That's the hook for things that must start eagerly, such as schedulers or message listeners.

## 6. The trap: lazy doesn't mean "created on first use"

```java
@Lazy public class LazyCache { ... }
public class Warmup { public Warmup(LazyCache cache) { ... } }   // eager
```

```
refresh() start
  LazyCache() created (marked @Lazy)
  Warmup(LazyCache) created
refresh() done
lazyCache is marked lazy: true
```

`lazyInit` only means "**`preInstantiateSingletons()` won't ask for me**". It doesn't stop anyone
else from asking. `Warmup` is eager, and building it calls `getBean("lazyCache")`, so the lazy bean
is created during startup anyway. In a real app, one eager bean that injects a lazy one is enough
to cancel the laziness, and nothing warns you. The same goes for `getBean` calls inside a
`BeanFactoryPostProcessor` or a `BeanPostProcessor`.

## 7. `@Lazy` on the injection point

```java
public SearchPage(@Lazy HeavyIndex index) { ... }
```

```
refresh() start
  SearchPage(@Lazy HeavyIndex) created, got HeavyIndex$$SpringCGLIB$$0
refresh() done
page.getIndex() is a proxy: true
calling page.getIndex().size():
  HeavyIndex() created (marked @Lazy)
size = 42
```

Here the dependency isn't resolved at all while `SearchPage` is built. The annotation-aware
autowire candidate resolver (`ContextAnnotationAutowireCandidateResolver`) sees `@Lazy` on the
parameter and injects a **lazy-resolution proxy** (CGLIB here, because `HeavyIndex` is a class; a
JDK proxy for an interface). The first method call on the proxy calls into the factory, which
creates `HeavyIndex`, and then delegates to it.

Two things must both be true for this to defer creation:

| `HeavyIndex` class | `SearchPage` parameter | `HeavyIndex` created |
|---|---|---|
| not lazy | `@Lazy` | at startup, by `preInstantiateSingletons()` itself |
| `@Lazy` | not `@Lazy` | at startup, pulled in by `SearchPage` (section 6) |
| `@Lazy` | `@Lazy` | on the first method call |

This is also one of the fixes for constructor cycles in
[circular-dependency-demo](../circular-dependency-demo/README.md).

## 8. A collaborator is fully configured before it's injected

The second paragraph of the docs: if A depends on B, **B is completely configured before the
setter on A is called**.

```java
ctx.registerBean(LifecycleLogger.class);
ctx.registerBean("shop", Shop.class);
ctx.registerBean("warehouse", Warehouse.class, bd -> bd.setInitMethodName("open"));
```

```
  Shop() constructed
  Warehouse() constructed
  Warehouse.setName(central)
  BPP before-init: warehouse
  Warehouse.afterPropertiesSet()
  Warehouse.open()               (init method)
  BPP after-init:  warehouse
  Shop.setWarehouse(..) injected, warehouse.isOpen() = true
  BPP before-init: shop
  BPP after-init:  shop
shop saw an open warehouse: true
```

Line by line:

1. `shop` is first in the pre-instantiation loop, so its constructor runs.
2. `populateBean(shop)` runs `AutowiredAnnotationBeanPostProcessor`, which finds the `@Autowired`
   setter and resolves its argument through `getBean("warehouse")`.
3. That call runs the **entire** creation of `warehouse`, nested inside step 2: constructor →
   property injection (`setName`) → `postProcessBeforeInitialization` → `afterPropertiesSet()` →
   custom init method → `postProcessAfterInitialization` (where an AOP proxy would replace it).
4. Only the finished (and possibly proxied) object is handed back and passed to
   `shop.setWarehouse(..)`. `isOpen()` is already `true`.
5. Then `shop` finishes its own initialization.

So inside a setter, `@PostConstruct` or `afterPropertiesSet()`, you can safely call methods on
your dependencies. The one exception the docs mention is a **circular** reference, where one side
receives an early, half-built object; that's the subject of
[circular-dependency-demo](../circular-dependency-demo/README.md).

### Prototypes are never pre-instantiated

The test `prototypeIsNeverPreInstantiated` registers `Engine` with prototype scope: `refresh()`
creates nothing, and each `getBean` creates a new one. A prototype can't be checked at startup
unless an eager singleton depends on it, so its configuration errors always show up on first use.

---

## Summary

| Situation | When the bean is created | When a config error shows up |
|---|---|---|
| Bare `DefaultListableBeanFactory` | first `getBean` | first `getBean` |
| `ApplicationContext`, singleton (default) | during `refresh()` | startup fails |
| `@Lazy` / `lazyInit = true` singleton | first `getBean` or first injection | first use |
| `@Lazy` bean injected into an eager bean | during `refresh()` | startup fails |
| `@Lazy` bean behind a `@Lazy` injection point | first method call on the proxy | that first call |
| Lazy by default + `@Lazy(false)` bean | during `refresh()` | startup fails |
| Prototype | every `getBean` / injection | first use |
| Dependency of a bean being created | before the dependent's setter/constructor gets it, fully initialized | together with the dependent |

## Pitfalls (beyond the docs)

- **Lazy init moves failures to production traffic.** With `spring.main.lazy-initialization=true`,
  a test that never touches a bean never builds it. The app starts, the tests pass, and the first
  real request hits the `BeanCreationException`. Boot's docs warn about this too. If you use it, at
  least add a test that calls `getBean` on every bean name, or keep it to local development.
- **Lazy also moves the cost.** Startup is faster, but the first request pays for creating the
  beans, sometimes a long chain of them. Latency spikes after deploys are a classic symptom.
- **One eager dependent cancels laziness, silently** (section 6). Check with a breakpoint or a log
  line in the constructor rather than trusting the annotation.
- **`@Lazy` proxies aren't the bean.** `==` with `getBean(..)`, `getClass()`, and `final` methods
  (CGLIB can't intercept them) behave differently. The test
  `lazyInjectionPointDefersCreationUntilFirstMethodCall` asserts `assertNotSame` for this reason.
- **"Starts fine" doesn't mean "configured right".** Eager creation only catches what constructors,
  injection and init methods check. A bean that reads a wrong URL lazily, at its first call, still
  fails later. Validate configuration in the constructor or init method (`ReportClient` style), or
  with `@ConfigurationProperties` + `@Validated` in Boot.
- **Spring 6.2+ background bootstrap.** `@Bean(bootstrap = Bean.Bootstrap.BACKGROUND)` lets
  `preInstantiateSingletons()` build a slow singleton on a `bootstrapExecutor` thread. It's still
  eager (the context waits for it at the end of `refresh()`), so it's not a substitute for `@Lazy`.

## Things to try

1. **Registration order.** In section 3, register `engine` before `car`. Predict whether the two
   lines change order, then run. Then explain why the order of *output* didn't depend on the order
   of *registration* in the original code.
2. **A lazy bean nobody asks for.** In section 4b, keep `invoiceService` lazy and never call
   `getBean`. Predict whether anything ever fails, then add a `TaxCalculator` lambda bean
   (`ctx.registerBean(TaxCalculator.class, () -> amount -> amount / 10)`) and check that
   `getBean` now works.
3. **Make the trap go away.** In section 6, put `@Lazy` on `Warmup`'s constructor parameter, as
   `SearchPage` does. Predict which line moves below `refresh() done`.
4. **`SmartInitializingSingleton`.** Make `Shop` implement `SmartInitializingSingleton` and print
   from `afterSingletonsInstantiated()`. Predict where the line appears in section 8, then do the
   same in section 5 with `Shop` lazy, and explain why it never prints.
5. **Lazy-init everything, then check.** Add a test that registers all of this module's working
   beans behind `LazyByDefault`, and then loops over `ctx.getBeanDefinitionNames()` calling
   `getBean` on each. Add `ReportClient` and watch it fail in the loop, not in `refresh()`. That's
   the cheap safety net for apps that use lazy init.

## References

- [Dependencies: Dependency Resolution Process](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html#beans-dependency-resolution)
- [Lazy-initialized Beans](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-lazy-init.html)
- [Customizing the Nature of a Bean: Initialization Callbacks](https://docs.spring.io/spring-framework/reference/core/beans/factory-nature.html)
- [Spring Boot: Lazy Initialization](https://docs.spring.io/spring-boot/reference/features/spring-application.html#features.spring-application.lazy-initialization)
- [`ConfigurableListableBeanFactory` Javadoc (`preInstantiateSingletons`)](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/ConfigurableListableBeanFactory.html)
- [`AbstractBeanDefinition` Javadoc (`getLazyInit`, `setLazyInit`)](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/AbstractBeanDefinition.html)
- [`@Lazy` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/Lazy.html)
- [`SmartInitializingSingleton` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/SmartInitializingSingleton.html)

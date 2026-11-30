# Prototype scope: a new instance per request, and nobody cleans up

A **prototype** bean definition is a recipe, not an object. Every `getBean(..)` call and every
injection point that resolves it runs the full creation path again and hands out a brand-new
instance, and the container keeps **no reference** to what it handed out. That one design decision
explains everything in this module: there is no cache to hit, nothing is created at startup, a
failure shows up only when someone asks, the container cannot destroy what it doesn't remember,
and a cycle can't be broken with an early reference because there is no "the" instance to expose.
The module traces `doGetBean`'s prototype branch with a bean-factory subclass, makes every
callback print, and then shows the traps.

It shows:

- **a new instance per `getBean` and per injection point**, and **no pre-instantiation**:
  `refresh()` creates zero prototypes;
- the **`doGetBean` prototype branch**: `beforePrototypeCreation` / `afterPrototypeCreation` around
  `createBean`, the **`prototypesCurrentlyInCreation` `ThreadLocal`** (a `String`, then a `Set` when
  nested), and **`registerDisposableBeanIfNecessary`** skipping the prototype;
- the **full creation lifecycle on every instance**: `@PostConstruct`, `afterPropertiesSet`,
  every `BeanPostProcessor`, and a real **AOP proxy** per instance;
- **no destruction on `close()`**, and the two manual `destroyBean` methods, which are **not**
  equivalent: the one-argument version skips a custom `destroyMethod`;
- a **broken prototype fails on first use**, not at startup (unless a singleton injects it);
- three pitfalls: a **prototype injected into a singleton** is resolved once per injection point,
  a **prototype ↔ prototype cycle** fails even with setter injection, and the reference docs'
  **"BeanPostProcessor that holds references"** cleanup idea keeps every prototype alive.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain, JUnit 5 for the tests. One extra dependency in this module's
[build.gradle.kts](build.gradle.kts): `jakarta.annotation:jakarta.annotation-api:3.0.0`, only for
`@PostConstruct` / `@PreDestroy` (same as [singleton-scope-demo](../singleton-scope-demo)). The AOP
part needs nothing extra: `spring-context` already depends on `spring-aop`, and
`BeanNameAutoProxyCreator` works without AspectJ.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: eight sections, one small context each. |
| [TracingBeanFactory](src/main/java/dev/shermuhammad/ioc/support/TracingBeanFactory.java) | `DefaultListableBeanFactory` subclass that prints `beforePrototypeCreation`, `afterPrototypeCreation` (with the raw `ThreadLocal` value), `registerDisposableBeanIfNecessary` and `registerDisposableBean`. |
| [Cart](src/main/java/dev/shermuhammad/ioc/beans/Cart.java) | A prototype with every callback: `@PostConstruct`, `afterPropertiesSet`, `@PreDestroy`, `DisposableBean.destroy`, and `release()` as a custom destroy method. Records which ones ran. |
| [Order](src/main/java/dev/shermuhammad/ioc/beans/Order.java) | A prototype that needs a `Cart`, for nested creation. |
| [ReceiptPrinter](src/main/java/dev/shermuhammad/ioc/beans/ReceiptPrinter.java) | A singleton with `@PreDestroy`, for contrast. |
| [ShopConfig](src/main/java/dev/shermuhammad/ioc/config/ShopConfig.java) | `@Bean(destroyMethod = "release") @Scope("prototype") Cart`, prototype `Order(Cart)`, singleton `ReceiptPrinter`. |
| [PriceCalculator](src/main/java/dev/shermuhammad/ioc/beans/PriceCalculator.java), [PricingConfig](src/main/java/dev/shermuhammad/ioc/config/PricingConfig.java) | A prototype, a printing BPP ([TracingPostProcessor](src/main/java/dev/shermuhammad/ioc/support/TracingPostProcessor.java)) and a `BeanNameAutoProxyCreator` with a shared [CallCounter](src/main/java/dev/shermuhammad/ioc/support/CallCounter.java) interceptor. |
| [PaymentClient](src/main/java/dev/shermuhammad/ioc/beans/PaymentClient.java), [BrokenConfig](src/main/java/dev/shermuhammad/ioc/config/BrokenConfig.java) | A prototype whose constructor always throws. |
| [Token](src/main/java/dev/shermuhammad/ioc/beans/Token.java), [Checkout](src/main/java/dev/shermuhammad/ioc/beans/Checkout.java), [CheckoutConfig](src/main/java/dev/shermuhammad/ioc/config/CheckoutConfig.java) | A quiet prototype and a singleton with two `@Autowired Token` fields plus an `ObjectProvider<Token>`. |
| [Left](src/main/java/dev/shermuhammad/ioc/beans/Left.java), [Right](src/main/java/dev/shermuhammad/ioc/beans/Right.java) | `@Component @Scope("prototype")`, each setter-injected with the other. |
| [Session](src/main/java/dev/shermuhammad/ioc/beans/Session.java), [PrototypeTracker](src/main/java/dev/shermuhammad/ioc/support/PrototypeTracker.java) | A prototype that counts its `@PreDestroy`, and the docs' cleanup BPP with strong or weak references. |
| [Ids](src/main/java/dev/shermuhammad/ioc/beans/Ids.java) | Numbers instances per class, so the output counts objects. |
| [PrototypeScopeTest](src/test/java/dev/shermuhammad/ioc/PrototypeScopeTest.java) | 22 tests: every section of `main`, plus `getBean(name, args)`, concurrent creation on two threads, `destroyScopedBean`, a broken prototype injected into a singleton, a scoped proxy over a prototype, and a singleton ↔ prototype cycle. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:prototype-scope-demo:run
./gradlew :01-ioc-container:prototype-scope-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0:

```
== 1. A new instance for every request ==
Carts created by refresh()    = 0  (prototypes are not pre-instantiated)
isPrototype(cart)             = true
getBean(Cart.class) twice:
  new Cart#1
  @PostConstruct          Cart#1
  afterPropertiesSet      Cart#1
  new Cart#2
  @PostConstruct          Cart#2
  afterPropertiesSet      Cart#2
same instance?                false  (Cart#1 vs Cart#2)
containsSingleton(cart)       = false  (nothing is cached)
close():
  @PreDestroy             ReceiptPrinter (singleton)

== 2. Inside doGetBean: the prototype branch ==
refresh():
  registerDisposableBeanIfNecessary(shopConfig)  prototype=false hasDestroyCallbacks=false
  registerDisposableBeanIfNecessary(receiptPrinter)  prototype=false hasDestroyCallbacks=true
    -> registerDisposableBean(receiptPrinter)  added to disposableBeans
getBean(Order.class):
  beforePrototypeCreation(order)  threadLocal="order"
    beforePrototypeCreation(cart)  threadLocal=Set[cart, order]
  new Cart#1
  @PostConstruct          Cart#1
  afterPropertiesSet      Cart#1
      registerDisposableBeanIfNecessary(cart)  prototype=true hasDestroyCallbacks=true
    afterPrototypeCreation(cart)   threadLocal=Set[order]
  new Order#1 with Cart#1
    registerDisposableBeanIfNecessary(order)  prototype=true hasDestroyCallbacks=false
  afterPrototypeCreation(order)   threadLocal=null
  -> Order#1 with Cart#1
close():
  @PreDestroy             ReceiptPrinter (singleton)

== 3. Every instance gets the full creation lifecycle ==
getBean(PriceCalculator.class) #1:
  new PriceCalculator#1
  BPP before init         PriceCalculator#1
  @PostConstruct          PriceCalculator#1
  afterPropertiesSet      PriceCalculator#1
  BPP after init          PriceCalculator#1  (AOP proxy? true, class PriceCalculator$$SpringCGLIB$$0)
getBean(PriceCalculator.class) #2:
  new PriceCalculator#2
  BPP before init         PriceCalculator#2
  @PostConstruct          PriceCalculator#2
  afterPropertiesSet      PriceCalculator#2
  BPP after init          PriceCalculator#2  (AOP proxy? true, class PriceCalculator$$SpringCGLIB$$0)
same proxy?                   false
  [callCounter] call #1 -> PriceCalculator#1
  [callCounter] call #2 -> PriceCalculator#2
interceptor instances         = 1 (callCounter is a singleton), calls = 2

== 4. The container does not destroy prototypes ==
  new Cart#1
  @PostConstruct          Cart#1
  afterPropertiesSet      Cart#1
  new Cart#2
  @PostConstruct          Cart#2
  afterPropertiesSet      Cart#2
  new Cart#3
  @PostConstruct          Cart#3
  afterPropertiesSet      Cart#3
bf.destroyBean(Cart#1)  // AutowireCapableBeanFactory.destroyBean(Object)
  @PreDestroy             Cart#1
  DisposableBean.destroy  Cart#1
bf.destroyBean("cart", Cart#2)  // ConfigurableBeanFactory.destroyBean(String, Object)
  @PreDestroy             Cart#2
  DisposableBean.destroy  Cart#2
  release (destroyMethod) Cart#2
ctx.close() with Cart#3 still alive:
  @PreDestroy             ReceiptPrinter (singleton)
callbacks on Cart#3 = [@PostConstruct, afterPropertiesSet]

== 5. A broken prototype fails on first use, not at startup ==
refresh() succeeded, PaymentClient attempts = 0
getBean(PaymentClient.class) -> BeanCreationException
  root cause: java.lang.IllegalStateException: payment.api-key is not set

== 6. Pitfall: a prototype injected into a singleton ==
first, second fields          = Token#1, Token#2
Tokens after refresh()        = 2
after 1000 calls of each      = 2  (fields still Token#1, Token#2)
after 1000 provider calls     = 1002  (ObjectProvider asks the container each time)

== 7. Pitfall: a cycle between prototypes ==
refresh() succeeded (nothing was created yet)
getBean(Left.class) -> UnsatisfiedDependencyException
  root cause: org.springframework.beans.factory.BeanCurrentlyInCreationException: Error creating bean with name 'left': Requested bean is currently in creation: Is there an unresolvable circular reference or an asynchronous initialization dependency?
same classes as singletons: left.right().left() == left? true

== 8. Pitfall: a BeanPostProcessor that tracks prototypes ==
strong references:
  sessions created            = 10000
  still reachable after GC    = 10000
  @PreDestroy ran on close    = 10000
weak references:
  sessions created            = 10000
  still reachable after GC    = 0
  @PreDestroy ran on close    = 0
```

The rest of this README explains every line.

---

## 1. A new instance for every request

```
Carts created by refresh()    = 0  (prototypes are not pre-instantiated)
...
same instance?                false  (Cart#1 vs Cart#2)
containsSingleton(cart)       = false  (nothing is cached)
```

`@Scope("prototype")` (or `ConfigurableBeanFactory.SCOPE_PROTOTYPE`) sets the bean definition's
scope string. `AbstractBeanDefinition.isPrototype()` is just `"prototype".equals(scope)`, and the
container branches on that in two places that matter: **creation** (`doGetBean`, section 2) and
**pre-instantiation**. `DefaultListableBeanFactory.preInstantiateSingletons()`, the last step of
`refresh()`, only touches definitions that are `!isAbstract() && isSingleton()` (and not lazy), so
a prototype is never created at startup. Zero carts after `refresh()`.

"Per request" means per call to `getBean`, **including the calls the container makes for you** while
it resolves an injection point. Two `@Autowired Cart` fields are two resolutions and get two carts
(section 6). Nothing ever enters `singletonObjects`, so `containsSingleton("cart")` stays `false`
no matter how many carts exist.

| | Singleton | Prototype |
|---|---|---|
| Instances | one per definition per container | one per `getBean` / injection point |
| Created | during `refresh()` (unless `@Lazy`) | on request only |
| Cached in `singletonObjects` | yes | never |
| Creation lock (`singletonLock`) | yes | **no**: concurrent requests create in parallel |
| Init callbacks, BPPs, AOP | once | on **every** instance |
| Destroy callbacks on `close()` | yes, in dependency order | **never** |
| Early reference for cycles | yes (setter/field injection) | **no**: any cycle fails |
| Who owns the object | the container | the caller |

`getBean(name, args...)` only really makes sense for prototypes: the arguments go to the factory
method or constructor of a **new** instance. With a singleton they would be ignored after the
first creation. See `getBeanWithArgumentsPassesThemToTheFactoryMethod`.

## 2. Inside `doGetBean`: the prototype branch

`AbstractBeanFactory.doGetBean` (spring-beans 7.1.0 sources) has three creation branches. The
prototype one is the shortest:

```java
else if (mbd.isPrototype()) {
    // It's a prototype -> create a new instance.
    Object prototypeInstance = null;
    try {
        beforePrototypeCreation(beanName);
        prototypeInstance = createBean(beanName, mbd, args);
    }
    finally {
        afterPrototypeCreation(beanName);
    }
    beanInstance = getObjectForBeanInstance(prototypeInstance, requiredType, name, beanName, mbd);
}
```

Compare with the singleton branch (see [singleton-scope-demo](../singleton-scope-demo)): there is
no `getSingleton(name, factory)`, so **no cache lookup, no `singletonLock`, no `addSingleton`**.
The same `createBean` → `doCreateBean` runs (instantiate, populate, initialize), and the result is
returned and forgotten.

### The `ThreadLocal` and the cycle check

```
  beforePrototypeCreation(order)  threadLocal="order"
    beforePrototypeCreation(cart)  threadLocal=Set[cart, order]
  ...
    afterPrototypeCreation(cart)   threadLocal=Set[order]
  ...
  afterPrototypeCreation(order)   threadLocal=null
```

`beforePrototypeCreation` records the name in `prototypesCurrentlyInCreation`, a `NamedThreadLocal<Object>`
field of `AbstractBeanFactory`. As a small optimisation the value is a plain `String` while only one
prototype is in creation, and becomes a `Set<String>` when a second one nests inside it. That's
exactly what the trace prints (`TracingBeanFactory` reads the field by reflection; it's private, an
implementation detail). `afterPrototypeCreation` removes the name, in a `finally`, and clears the
`ThreadLocal` when it becomes empty.

The marker exists for one check, near the top of `doGetBean`, before any branch:

```java
// Fail if we're already creating this bean instance:
// We're assumably within a circular reference.
if (isPrototypeCurrentlyInCreation(beanName)) {
    throw new BeanCurrentlyInCreationException(beanName);
}
```

Why a `ThreadLocal` and not a shared set like `singletonsCurrentlyInCreation`? Because prototypes
have no lock: two threads may legitimately create the same prototype **at the same time**, and that
is not a cycle. A shared set would make the second thread fail. The test
`inCreationMarkerIsPerThreadSoConcurrentCreationIsNotACycle` holds two threads inside the same
prototype's constructor at once with a `CyclicBarrier`; both succeed. Only a re-entrant request **on
the same thread** (A's creation asking for A again) means a cycle. Section 7 shows it firing.

### Why `destroy()` never runs: the deciding line

```
  registerDisposableBeanIfNecessary(receiptPrinter)  prototype=false hasDestroyCallbacks=true
    -> registerDisposableBean(receiptPrinter)  added to disposableBeans
  ...
      registerDisposableBeanIfNecessary(cart)  prototype=true hasDestroyCallbacks=true
```

At the end of `doCreateBean`, every bean goes through
`AbstractBeanFactory.registerDisposableBeanIfNecessary`, whose first line is:

```java
if (!mbd.isPrototype() && requiresDestruction(bean, mbd)) {
    if (mbd.isSingleton()) {
        registerDisposableBean(beanName, new DisposableBeanAdapter(..));
    }
    else {
        // A bean with a custom scope...
        scope.registerDestructionCallback(beanName, new DisposableBeanAdapter(..));
    }
}
```

`Cart` *has* destroy callbacks (`hasDestroyCallbacks=true`, that's `requiresDestruction`), but
`!mbd.isPrototype()` is false, so no `DisposableBeanAdapter` is created and nothing is added to
`disposableBeans`. `close()` → `destroySingletons()` only walks `disposableBeans`, so it can't know
the cart exists. Singletons go into `disposableBeans`; custom scopes (request, session, ...) get a
destruction callback registered **with the scope**; prototypes get neither. This is the answer to
check question 1.

## 3. Every instance gets the full creation lifecycle

```
getBean(PriceCalculator.class) #1:
  new PriceCalculator#1
  BPP before init         PriceCalculator#1
  @PostConstruct          PriceCalculator#1
  afterPropertiesSet      PriceCalculator#1
  BPP after init          PriceCalculator#1  (AOP proxy? true, class PriceCalculator$$SpringCGLIB$$0)
getBean(PriceCalculator.class) #2:
  ... the same five lines for #2 ...
same proxy?                   false
```

Prototype only affects caching and destruction. Creation is the same `doCreateBean` as for a
singleton, so **every** instance gets `populateBean` (autowiring), `Aware` callbacks,
`postProcessBeforeInitialization`, `@PostConstruct`, `afterPropertiesSet`, the init method and
`postProcessAfterInitialization`. That includes **auto-proxying**: `BeanNameAutoProxyCreator` is a
`BeanPostProcessor` (the same `AbstractAutoProxyCreator` family behind `@Transactional`, `@Async`
and `@EnableAspectJAutoProxy`), so it wraps each new instance in its own CGLIB proxy. Two `getBean`
calls → two targets → two proxies, while the `CallCounter` interceptor is a singleton shared by all
of them (`calls = 2`, one per target). Creation cost is paid every time: for a heavily advised
prototype requested in a hot loop, proxy creation can show up in a profile.

### A detail in the order: why "BPP before" runs before `@PostConstruct`

`@PostConstruct` is not a container feature; `CommonAnnotationBeanPostProcessor` invokes it from its
own `postProcessBeforeInitialization`. It is `PriorityOrdered`, so you might expect it to run first.
It doesn't, because it is also a `MergedBeanDefinitionPostProcessor`, and
`PostProcessorRegistrationDelegate.registerBeanPostProcessors` ends with "re-register all internal
BeanPostProcessors", which **moves those to the end of the chain**. So an unordered custom BPP's
"before" callback sees the bean *before* `@PostConstruct` has run. On the "after" side,
`BeanNameAutoProxyCreator` (`Ordered`, lowest precedence) runs before the unordered
`TracingPostProcessor`, which is why the latter already receives the proxy. This holds for
singletons too; prototypes just make it visible on every instance.

## 4. The container does not destroy prototypes

```
bf.destroyBean(Cart#1)  // AutowireCapableBeanFactory.destroyBean(Object)
  @PreDestroy             Cart#1
  DisposableBean.destroy  Cart#1
bf.destroyBean("cart", Cart#2)  // ConfigurableBeanFactory.destroyBean(String, Object)
  @PreDestroy             Cart#2
  DisposableBean.destroy  Cart#2
  release (destroyMethod) Cart#2
ctx.close() with Cart#3 still alive:
  @PreDestroy             ReceiptPrinter (singleton)
callbacks on Cart#3 = [@PostConstruct, afterPropertiesSet]
```

The docs put it this way: for prototypes the container instantiates, configures and assembles the
object and hands it to the client, "with no further record of that prototype instance". The client
owns it, including cleanup. `Cart#3` shows the default: `close()` runs the singleton's `@PreDestroy`
and nothing else.

To clean up a prototype through the container, call `destroyBean` yourself. `ctx.getBeanFactory()`
returns a `ConfigurableListableBeanFactory`, which inherits **two** `destroyBean` methods, and they
are not the same:

| Method | Builds a `DisposableBeanAdapter` from | Runs |
|---|---|---|
| `AutowireCapableBeanFactory.destroyBean(Object)` | the object only (no bean definition) | `DestructionAwareBeanPostProcessor`s (so `@PreDestroy`) and `DisposableBean.destroy()` |
| `ConfigurableBeanFactory.destroyBean(String, Object)` | the object **and** the merged bean definition | all of the above **plus** the definition's destroy method (`@Bean(destroyMethod=..)`, inferred `close()`/`shutdown()`, `AutoCloseable`) |

The one-argument version is meant for objects the factory doesn't know (`createBean(Class)`,
`autowireBean(..)`), so it has no definition to read a destroy method from. For a prototype that
has a definition, prefer `destroyBean(name, bean)`; `Cart#1` never got `release()`.

`ConfigurableBeanFactory.destroyScopedBean(name)` looks like it should work, but it's for **custom**
scopes only and throws `IllegalArgumentException` ("does not correspond to an object in a mutable
scope") for singletons and prototypes (`destroyScopedBeanRefusesPrototypes`).

Usually the simplest answer is not to give a prototype resources that need closing, or to
`try (var x = provider.getObject()) { .. }` an `AutoCloseable` prototype in the caller that owns it.

## 5. A broken prototype fails on first use, not at startup

```
refresh() succeeded, PaymentClient attempts = 0
getBean(PaymentClient.class) -> BeanCreationException
  root cause: java.lang.IllegalStateException: payment.api-key is not set
```

Because prototypes are skipped by `preInstantiateSingletons()`, `refresh()` never calls the
factory method, so a missing property, a bad constructor or a failing `@PostConstruct` stays hidden
until the first request, which may be hours after deployment. Two refinements, both tested:

- **It fails on every request.** Nothing is cached, not even the failure: each `getBean` calls the
  factory method again (`brokenPrototypeFailsOnlyOnFirstUse` counts two attempts).
- **It fails at startup after all if a singleton injects it**
  (`brokenPrototypeInjectedIntoASingletonFailsAtStartup`): creating that singleton during
  `refresh()` requests the prototype. In practice most prototypes are reached this way, so "fails on
  first use" mostly bites prototypes that are only looked up lazily (`ObjectProvider`, `@Lookup`,
  `getBean`).

What *is* checked at startup is the definition itself: the class must exist and the factory method
must resolve. A Spring Boot `ApplicationContextRunner` / `@SpringBootTest` that calls `getBean` on
each prototype is a cheap way to catch the rest early.

## 6. Pitfall: a prototype injected into a singleton

```
first, second fields          = Token#1, Token#2
Tokens after refresh()        = 2
after 1000 calls of each      = 2  (fields still Token#1, Token#2)
after 1000 provider calls     = 1002  (ObjectProvider asks the container each time)
```

`Checkout` is a singleton with two `@Autowired Token` fields. `AutowiredAnnotationBeanPostProcessor`
resolves each field once, while `populateBean` runs for the singleton, so there are **two** tokens,
one per injection point, and they never change. The prototype definition is honoured; the holder
simply never asks again. Calling `checkout.first()` 1000 times is a field read, not a container
call, so the count stays at 2. This is the answer to check question 2.

To get a new instance per use, ask the container per use: `ObjectProvider<Token>.getObject()` (as
`fresh()` does here), `jakarta.inject.Provider`, `@Lookup` method injection, or a scoped proxy. They
are compared in [lookup-method-injection-demo](../lookup-method-injection-demo). One trap worth
repeating, tested in `scopedProxyOverAPrototypeCreatesATargetPerMethodCall`: with
`@Scope(value = "prototype", proxyMode = TARGET_CLASS)`, **every method call** on the proxy fetches a
new target, so `increment(); increment(); value()` returns `0` from a third, fresh object. A scoped
proxy over a prototype only suits stateless targets.

## 7. Pitfall: a cycle between prototypes

```
refresh() succeeded (nothing was created yet)
getBean(Left.class) -> UnsatisfiedDependencyException
  root cause: ...BeanCurrentlyInCreationException: Error creating bean with name 'left': Requested bean is currently in creation: ...
same classes as singletons: left.right().left() == left? true
```

`Left` and `Right` are prototypes with setter injection. `getBean(Left)` marks `left` in creation,
instantiates it, and in `populateBean` asks for a `Right`. Creating `Right` asks for a `Left`, and
`doGetBean("left")` finds `left` in this thread's `prototypesCurrentlyInCreation`, so it throws
`BeanCurrentlyInCreationException`. It surfaces wrapped in `UnsatisfiedDependencyException`s (one
per injection point on the way back up); read the most specific cause.

Setter injection is what makes singleton cycles work, so why not here? Singletons break the cycle by
publishing an **early reference** to the half-built instance (`singletonFactories` →
`earlySingletonObjects`). `doCreateBean` decides that with

```java
boolean earlySingletonExposure = (mbd.isSingleton() && this.allowCircularReferences &&
        isSingletonCurrentlyInCreation(beanName));
```

and for a prototype `mbd.isSingleton()` is false. It couldn't be otherwise: the inner request for
`Left` must produce a **new** `Left` by definition, which needs a new `Right`, which needs a new
`Left`... an infinite chain, so Spring stops at the first repeat. The second line of the output runs
the same classes as singletons and the cycle resolves.

A **singleton ↔ prototype** cycle can work, if the singleton is created first
(`singletonToPrototypeCycleWorksWhenTheSingletonIsCreatedFirst`): singleton `Left` is exposed early,
the new prototype `Right` receives that early reference, done. Ask for the prototype first and it
fails the same way, so don't rely on it.

See [circular-dependency-demo](../circular-dependency-demo) for the singleton side.

## 8. Pitfall: a BeanPostProcessor that tracks prototypes

The reference docs suggest that, to have the container release resources held by prototypes, you
write a custom bean post-processor that keeps references to the beans needing cleanup. [PrototypeTracker](src/main/java/dev/shermuhammad/ioc/support/PrototypeTracker.java) does
exactly that: `postProcessAfterInitialization` remembers every prototype, and because the tracker
is itself a singleton with `DisposableBean`, its `destroy()` runs on `close()` and calls
`destroyBean(name, bean)` for each one.

```
strong references:
  sessions created            = 10000
  still reachable after GC    = 10000
  @PreDestroy ran on close    = 10000
weak references:
  sessions created            = 10000
  still reachable after GC    = 0
  @PreDestroy ran on close    = 0
```

With **strong references** cleanup works, but the tracker now holds every prototype ever created
for the life of the context. The callers dropped all 10 000 sessions; the GC can't collect any of
them. In a long-running application that creates prototypes per request this is an unbounded
**memory leak**, and the prototypes are destroyed only at shutdown, long after they stopped
mattering.

With **weak references** the leak is gone (all 10 000 collected), but so is the cleanup: by
`close()` there is nothing left to call `@PreDestroy` on. If the prototype holds a non-memory
resource (a socket, a file handle), weak references just trade a memory leak for a resource leak.
Neither variant fixes the real problem, which is that **"when is this prototype finished?" is known
only to the caller**. Practical options:

- let the caller close it (`AutoCloseable` + try-with-resources, or `destroyBean(name, bean)`);
- if cleanup must not depend on the caller, use `java.lang.ref.Cleaner` on a separate state object
  (not on the bean itself), so cleanup runs when the bean becomes unreachable;
- if the lifetime matches a request, session or thread, use that scope instead: custom scopes do
  get destruction callbacks (section 2);
- if the tracker must exist, bound it (remove entries when callers report completion) and make it
  thread-safe; this one is `synchronized`, because prototypes may be created on many threads.

---

## Summary

| Situation | Result |
|---|---|
| `refresh()` | No prototype is created |
| `getBean` / each injection point | A new instance, full creation lifecycle, nothing cached |
| In `doGetBean` | cycle check → `beforePrototypeCreation` → `createBean` → `afterPrototypeCreation`; no lock |
| `prototypesCurrentlyInCreation` | Per-thread; `String` for one, `Set` when nested |
| BPPs and AOP | Applied to every instance; the interceptors themselves are usually singletons |
| `ctx.close()` | Prototypes are ignored: `registerDisposableBeanIfNecessary` skips them |
| `destroyBean(bean)` | `@PreDestroy` + `DisposableBean`, **no** custom destroy method |
| `destroyBean(name, bean)` | All destroy callbacks |
| `destroyScopedBean(name)` | `IllegalArgumentException` for a prototype |
| Broken prototype | Fails on first (and every) request, or at startup if a singleton injects it |
| Prototype in a singleton | Resolved once per injection point, at the singleton's creation |
| `ObjectProvider.getObject()` | A new instance per call |
| Scoped proxy over a prototype | A new target per **method call** |
| Prototype ↔ prototype cycle | `BeanCurrentlyInCreationException`, setter injection or not |
| BPP tracking prototypes | Strong refs: leak until close. Weak refs: no cleanup |

## Answers to the check questions

**1. Which line decides that `destroy()` never runs on `close()` for a prototype `DisposableBean`?**
The first line of `AbstractBeanFactory.registerDisposableBeanIfNecessary(..)`, called at the end of
`doCreateBean`:
`if (!mbd.isPrototype() && requiresDestruction(bean, mbd))`. For a prototype the condition is false,
so no `DisposableBeanAdapter` is registered in `disposableBeans` (nor with a scope), and
`destroySingletons()` on `close()` only iterates `disposableBeans`. Section 2 prints it:
`registerDisposableBeanIfNecessary(cart) prototype=true hasDestroyCallbacks=true` with no
`registerDisposableBean` line after it.

**2. A singleton has two `@Autowired` fields of the same prototype type. How many instances, and
after 1000 method calls?** Two, one per injection point, created while the singleton is populated
during `refresh()`. After 1000 calls still two: the methods read the fields; nobody asks the
container again. Only a per-call lookup (`ObjectProvider`, `@Lookup`, `Provider`) creates more
(1000 more in section 6).

## Corrections and additions to the lesson

Everything the lesson claimed held up when run on 7.1.0. These refine it:

- **The two `destroyBean` methods differ.** `ctx.getBeanFactory().destroyBean(bean)` resolves to
  `AutowireCapableBeanFactory.destroyBean(Object)`: it runs `@PreDestroy` and
  `DisposableBean.destroy()` but **not** a `@Bean(destroyMethod = ..)` or inferred `close()`.
  `destroyBean(name, bean)` runs all of them. `destroyScopedBean` rejects prototypes.
- **Callback order with a custom BPP**: an unordered custom BPP's `postProcessBeforeInitialization`
  runs **before** `@PostConstruct`, because `CommonAnnotationBeanPostProcessor` is re-registered at
  the end of the chain as an "internal" `MergedBeanDefinitionPostProcessor`.
- **"Fails only on first use"** needs two caveats: it fails on every later use too (no caching), and
  at startup if any eager singleton injects the prototype.
- **The `ThreadLocal`** is the reason concurrent creation of one prototype on two threads is not a
  false cycle; there is no creation lock for prototypes at all.
- **Cycles**: the root cause is that `earlySingletonExposure` requires `mbd.isSingleton()`. A
  singleton ↔ prototype cycle can still resolve when the singleton is created first.
- **The docs' tracking BPP**: weak references remove the memory leak but also the cleanup; it's a
  trade, not a fix.

## Pitfalls (beyond the docs)

- **`@Scope("prototype")` on a `@Component` that ends up in a singleton changes nothing visible.**
  Most "my prototype behaves like a singleton" bugs are section 6. Check *who* resolves it and how
  often, not the annotation.
- **Prototype + `@Transactional` / `@Async` is expensive.** Each instance gets its own proxy, built
  by the auto-proxy creator on every request. Fine for occasional use, a measurable cost in a loop.
- **Thread-safety moves, it doesn't vanish.** A prototype held by a singleton is shared by every
  thread that uses the singleton, exactly like singleton state.
- **`@PreDestroy` on a prototype is silently dead code** unless someone calls `destroyBean`. No
  warning is logged. Code review is the only guard.
- **Spring Boot** doesn't change prototype semantics. It does make section 5 rarer in practice (most
  prototypes sit behind eagerly created singletons) and section 6 more common (constructor injection
  into `@Service` singletons everywhere). `spring.main.lazy-initialization=true` doesn't affect
  prototypes; they are lazy already.
- **Test contexts**: `@SpringBootTest` context caching shares singletons between test classes, but
  each `getBean` of a prototype is still fresh, so state leaks between tests come from singletons,
  not prototypes.

## Things to try

1. **Ordered BPP.** Make `TracingPostProcessor` implement `PriorityOrdered` with
   `HIGHEST_PRECEDENCE`. Predict where "BPP before init" appears relative to `@PostConstruct`, and
   whether "BPP after init" still sees a proxy. Then check `PostProcessorRegistrationDelegate`.
2. **Self-cycle.** Give `Left` an `@Autowired` setter for `Left`. Predict the exception and the
   `threadLocal` value at the moment it's thrown (add `TracingBeanFactory` to the context to check).
3. **Inferred destroy method.** Make `Cart` implement `AutoCloseable` and remove
   `destroyMethod = "release"` from `ShopConfig`. Predict which of the two `destroyBean` calls in
   section 4 calls `close()`.
4. **A custom scope gets callbacks.** Register `SimpleThreadScope` under `"thread"`
   (`ctx.getBeanFactory().registerScope(..)`), move `Cart` to it, and predict what
   `registerDisposableBeanIfNecessary` prints. Then read `SimpleThreadScope.registerDestructionCallback`
   and predict whether `close()` destroys the cart.
5. **Prototype-first cycle.** In `singletonToPrototypeCycleWorksWhenTheSingletonIsCreatedFirst`,
   make `Left` `@Lazy` and call `ctx.getBean(Right.class)` first. Predict whether it works and which
   bean name appears in the exception, if any.

## References

- [Bean Scopes: The Prototype Scope](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-prototype)
- [Singleton Beans with Prototype-bean Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-sing-prot-interaction)
- [Scoped Beans as Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other-injection)
- [Customizing Beans by Using a `BeanPostProcessor`](https://docs.spring.io/spring-framework/reference/core/beans/factory-extension.html#beans-factory-extension-bpp)
- [`AbstractBeanFactory` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/AbstractBeanFactory.html) (`beforePrototypeCreation`, `registerDisposableBeanIfNecessary`, `destroyBean`)
- [`AutowireCapableBeanFactory#destroyBean(Object)` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/AutowireCapableBeanFactory.html#destroyBean(java.lang.Object))
- [`ConfigurableBeanFactory#destroyBean(String, Object)` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/ConfigurableBeanFactory.html#destroyBean(java.lang.String,java.lang.Object))
- [`BeanCurrentlyInCreationException` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/BeanCurrentlyInCreationException.html)
- [`ObjectProvider` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/ObjectProvider.html)
- [`BeanNameAutoProxyCreator` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/BeanNameAutoProxyCreator.html)

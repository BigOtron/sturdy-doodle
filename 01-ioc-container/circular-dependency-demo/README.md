# Circular Dependencies: what Spring does when two beans need each other

The short version: **a circular dependency is a loop in the bean graph (A needs B, B needs A).
Spring can only break the loop by handing one bean to the other before it's finished. That's
possible when the dependency is set after the constructor (setter or field injection), but not
when it's a constructor argument, because before the constructor returns there's no object to
hand over.** This module builds each kind of loop in an `AnnotationConfigApplicationContext`,
makes every constructor, setter and callback print when it runs, and so shows exactly where the
container hands out a half-built bean and where it gives up.

It shows:

- that a **constructor cycle** always fails with **`BeanCurrentlyInCreationException`**;
- that a **setter cycle** works because Spring exposes an **early reference**, and that the bean
  on the other side receives a **half-built** object (its own dependency is still `null`);
- that **`setAllowCircularReferences(false)`**, which is Spring Boot's default, makes the setter
  cycle fail too;
- that a **mixed cycle** (one constructor, one setter) works or fails depending only on **which
  bean is created first**;
- two fixes for a constructor cycle: **`@Lazy`** on the parameter and **`ObjectProvider`**;
- the trap: a setter cycle plus a **proxying `BeanPostProcessor`** can leave a bean holding the
  **raw** object instead of the proxy. Spring checks for that, but since **6.2.3** a context's
  `refresh()` logs that error at INFO and retries instead of failing.

The reference docs explain this with XML examples. This module uses annotation and programmatic
config only; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests. `spring-context` already pulls in
`spring-aop`, which the proxy examples use (`ProxyFactory`), so no extra dependencies.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: builds one small context per scenario, calls `refresh()`, and prints what was created, in what order, or the root cause of the failure. |
| [CtorA](src/main/java/dev/shermuhammad/ioc/beans/ctor/CtorA.java), [CtorB](src/main/java/dev/shermuhammad/ioc/beans/ctor/CtorB.java) | A constructor cycle: each one's constructor needs the other. |
| [SetterA](src/main/java/dev/shermuhammad/ioc/beans/setter/SetterA.java), [SetterB](src/main/java/dev/shermuhammad/ioc/beans/setter/SetterB.java) | A setter cycle. `SetterB` records whether the `SetterA` it got was finished. |
| [CtorSide](src/main/java/dev/shermuhammad/ioc/beans/mixed/CtorSide.java), [SetterSide](src/main/java/dev/shermuhammad/ioc/beans/mixed/SetterSide.java) | A mixed cycle: constructor injection on one side, setter injection on the other. |
| [LazyA](src/main/java/dev/shermuhammad/ioc/beans/fix/LazyA.java), [LazyB](src/main/java/dev/shermuhammad/ioc/beans/fix/LazyB.java) | A constructor cycle broken with `@Lazy` on `LazyA`'s parameter. |
| [ProviderA](src/main/java/dev/shermuhammad/ioc/beans/fix/ProviderA.java), [ProviderB](src/main/java/dev/shermuhammad/ioc/beans/fix/ProviderB.java) | A constructor cycle broken with `ObjectProvider<ProviderB>`. |
| [Payment](src/main/java/dev/shermuhammad/ioc/beans/proxy/Payment.java), [Ledger](src/main/java/dev/shermuhammad/ioc/beans/proxy/Ledger.java) | A setter cycle where `payment` gets wrapped in a proxy. |
| [LateWrapper](src/main/java/dev/shermuhammad/ioc/bpp/LateWrapper.java) | A plain `BeanPostProcessor` that wraps `payment` in `postProcessAfterInitialization` only. |
| [EarlyWrapper](src/main/java/dev/shermuhammad/ioc/bpp/EarlyWrapper.java) | A `SmartInstantiationAwareBeanPostProcessor` that also wraps the early reference, the way Spring's own auto-proxy creator does. |
| [EarlyReferenceLogger](src/main/java/dev/shermuhammad/ioc/bpp/EarlyReferenceLogger.java) | Prints when the container hands out an early reference. |
| [Proxies](src/main/java/dev/shermuhammad/ioc/bpp/Proxies.java) | Helper: wraps an object in a CGLIB proxy with `ProxyFactory`, and checks for one with `AopUtils`. |
| [CircularDependencyTest](src/test/java/dev/shermuhammad/ioc/CircularDependencyTest.java) | 12 tests: every scenario of `main`, plus the prototype cycle and the raw-version error on a bare factory. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:circular-dependency-demo:run
./gradlew :01-ioc-container:circular-dependency-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 (standard output only;
Spring's own log lines go to standard error and are quoted in the sections where they matter):

```
== 1. Constructor cycle: CtorA(CtorB), CtorB(CtorA) ==
refresh() FAILED
  thrown    : UnsatisfiedDependencyException
  root cause: BeanCurrentlyInCreationException
  message   : Error creating bean with name 'ctorA': Requested bean is currently in creation: Is there an unresolvable circular reference or an asynchronous initialization dependency?

== 2. Setter cycle: SetterA.setB(..), SetterB.setA(..) ==
  SetterA()                    constructed
  SetterB()                    constructed
  >> early reference to 'setterA' handed out (not finished yet)
  SetterB.setA(SetterA)        injected, a.getB() = null
  SetterB.afterPropertiesSet() SetterB is finished, a.getB() = null
  SetterA.setB(SetterB)        injected
  SetterA.afterPropertiesSet() SetterA is finished
refresh() OK
a.getB() == b             : true
b.getA() == a             : true
B saw a finished A in init: false

== 3. Same setter cycle, setAllowCircularReferences(false) ==
  SetterA()                    constructed
  SetterB()                    constructed
refresh() FAILED
  thrown    : UnsatisfiedDependencyException
  root cause: BeanCurrentlyInCreationException
  message   : Error creating bean with name 'setterA': Requested bean is currently in creation: Is there an unresolvable circular reference or an asynchronous initialization dependency?

== 4. Mixed cycle: the order of creation decides ==
-- ctorSide created first:
  SetterSide() constructed
refresh() FAILED
  thrown    : UnsatisfiedDependencyException
  root cause: BeanCurrentlyInCreationException
  message   : Error creating bean with name 'ctorSide': Requested bean is currently in creation: Is there an unresolvable circular reference or an asynchronous initialization dependency?
-- setterSide created first:
  SetterSide() constructed
  CtorSide(SetterSide) constructed
  SetterSide.setCtorSide(CtorSide) injected
refresh() OK

== 5. Fixing a constructor cycle ==
-- @Lazy:
  LazyA(@Lazy LazyB) constructed, got LazyB$$SpringCGLIB$$0
  LazyB(LazyA) constructed
a.getB() is a proxy       : true
a.getB().hello()          : hello from LazyB
a.getB().getA() == a      : true
-- ObjectProvider:
  ProviderA(ObjectProvider<ProviderB>) constructed
  ProviderB(ProviderA) constructed
a.getB() == bean providerB: true
a.getB().getA() == a      : true

== 6. Trap: a setter cycle plus a proxy ==
-- plain BeanPostProcessor that wraps after init:
  LateWrapper: wrapping payment after init
  LateWrapper: wrapping payment after init
refresh() OK (the first failure was only logged at INFO)
getBean(payment) is proxy : true
ledger holds that proxy   : true
-- SmartInstantiationAwareBeanPostProcessor that also wraps the early reference:
  EarlyWrapper: early reference to payment requested, wrapping now
  EarlyWrapper: payment already wrapped early, returning raw bean
getBean(payment) is proxy : true
ledger holds that proxy   : true
```

The rest of this README explains every line.

---

## 1. What a circular dependency is

```
ctorA ──needs──▶ ctorB
  ▲                │
  └─────needs──────┘
```

A loop can be longer (A → B → C → A); the mechanics are the same. What the docs say (the
"Circular dependencies" note in *Dependency Resolution Process*):

- **[Docs]** With mostly constructor injection, a cycle that can't be resolved makes the container
  throw `BeanCurrentlyInCreationException` at runtime.
- **[Docs]** One fix is to configure some of the classes with setters instead of constructors, or
  to avoid constructor injection on that side. The docs add that this is *not recommended*: it's
  a way out, not a design.
- **[Docs]** In a cycle, one bean is injected into the other before it's fully initialized
  ("a classic chicken-and-egg scenario").

Everything below that isn't marked **[Docs]** is what the code and the 7.1.0 source show.

### How the container notices a loop

`DefaultSingletonBeanRegistry` (the singleton part of every bean factory) keeps, among others:

| Field | Holds |
|---|---|
| `singletonsCurrentlyInCreation` | names of singletons whose creation has started but not finished |
| `singletonObjects` | finished singletons |
| `singletonFactories` | for a bean that's been constructed but not finished, a lambda that returns an **early reference** to it |
| `earlySingletonObjects` | early references already handed out (so the lambda runs at most once) |

These three maps are what people call the **three-level cache**. Creating a singleton
(`AbstractAutowireCapableBeanFactory.doCreateBean`) goes like this:

```
getBean("a")
 ├─ getSingleton("a"): look in singletonObjects → earlySingletonObjects → singletonFactories
 ├─ beforeSingletonCreation("a"): add to singletonsCurrentlyInCreation
 │      (already there? → BeanCurrentlyInCreationException)
 ├─ createBeanInstance      → the constructor runs (constructor arguments are resolved HERE)
 ├─ addSingletonFactory("a", () -> getEarlyBeanReference(...))   ← only after the constructor
 ├─ populateBean            → setters / fields injected
 ├─ initializeBean          → Aware callbacks, BPP before-init, afterPropertiesSet, BPP after-init
 ├─ raw-version check       (section 7)
 └─ addSingleton("a")       → into singletonObjects, out of the other two maps
```

The whole topic follows from one fact: **the early reference only exists after the constructor
has returned.** If the loop comes back to a bean while it's still inside its constructor, there's
nothing to hand out, and the bean's name is already in `singletonsCurrentlyInCreation`, so Spring
throws.

## 2. A constructor cycle fails

```java
public CtorA(CtorB b) { ... }
public CtorB(CtorA a) { ... }
```

```
== 1. Constructor cycle: CtorA(CtorB), CtorB(CtorA) ==
refresh() FAILED
  thrown    : UnsatisfiedDependencyException
  root cause: BeanCurrentlyInCreationException
  message   : Error creating bean with name 'ctorA': Requested bean is currently in creation: ...
```

Step by step:

1. `refresh()` pre-instantiates singletons in registration order, so `ctorA` comes first.
   `ctorA` goes into `singletonsCurrentlyInCreation`.
2. To call `CtorA(CtorB)`, Spring resolves the argument: `getBean("ctorB")`.
3. `ctorB` goes into the set; to call `CtorB(CtorA)` Spring asks for `ctorA` again.
4. `ctorA` isn't finished, and it has no early factory, because its constructor never returned.
   `beforeSingletonCreation("ctorA")` finds the name already in the set and throws.

Notice that **neither constructor printed**: no object was ever made. The exception is wrapped
twice, once per injection point, and Spring logs the whole chain as a WARNING:

```
Error creating bean with name 'ctorA': Unsatisfied dependency expressed through constructor parameter 0:
Error creating bean with name 'ctorB': Unsatisfied dependency expressed through constructor parameter 0:
Error creating bean with name 'ctorA': Requested bean is currently in creation: ...
```

Read that chain to find the loop: the bean named twice (`ctorA … ctorA`) closes it.
`NestedExceptionUtils.getMostSpecificCause(e)` gives you the `BeanCurrentlyInCreationException`
at the bottom, and its `getBeanName()` is `ctorA`. Test: `constructorCycleFails`.

## 3. A setter cycle works, with a half-built bean

```java
@Autowired public void setB(SetterB b) { ... }   // in SetterA
@Autowired public void setA(SetterA a) { ... }   // in SetterB
```

```
  SetterA()                    constructed
  SetterB()                    constructed
  >> early reference to 'setterA' handed out (not finished yet)
  SetterB.setA(SetterA)        injected, a.getB() = null
  SetterB.afterPropertiesSet() SetterB is finished, a.getB() = null
  SetterA.setB(SetterB)        injected
  SetterA.afterPropertiesSet() SetterA is finished
refresh() OK
```

Line by line:

1. `SetterA()`: the constructor needs nothing, so it returns. Spring now registers the early
   factory for `setterA`.
2. `populateBean(setterA)` needs a `SetterB`, so `SetterB()` is constructed.
3. `populateBean(setterB)` needs a `SetterA`. `getSingleton("setterA")` finds no finished bean but
   does find the early factory, runs it, and moves the result to `earlySingletonObjects`. Running
   that factory calls `getEarlyBeanReference` on every `SmartInstantiationAwareBeanPostProcessor`.
   That's the hook [EarlyReferenceLogger](src/main/java/dev/shermuhammad/ioc/bpp/EarlyReferenceLogger.java)
   uses to print the `>>` line. It appears **only for `setterA`**: nobody ever asks for `setterB`
   before it's finished.
4. `SetterB.setA(...)` receives that early `SetterA`, whose `b` is still `null`.
5. `SetterB` is initialized and **finished first**, although `setterA` was started first. Its
   `afterPropertiesSet()` still sees `a.getB() = null`.
6. Back in `setterA`: `setB` gets the finished `SetterB`, then `setterA` is initialized.

After `refresh()`, everything is consistent:

```
a.getB() == b             : true
b.getA() == a             : true
B saw a finished A in init: false
```

The early reference is the same object that later becomes the finished bean (no proxy here), so
both sides point at the real singletons. The last line is the **trap**: during its own init
callback, `SetterB` had an `A` that wasn't ready. Any `afterPropertiesSet()` or `@PostConstruct`
on the "inner" bean of a cycle that calls into the other bean can hit a `null` or skipped setup.
Tests: `setterCycleWorksAndWiresTheSameInstances`, `setterCycleHandsOutAHalfBuiltBean`.

Field injection (`@Autowired` on a field) works the same way as setters here: both happen in
`populateBean`, after the constructor.

## 4. `setAllowCircularReferences(false)`: what Spring Boot does

```java
ctx.setAllowCircularReferences(false);
```

```
  SetterA()                    constructed
  SetterB()                    constructed
refresh() FAILED
  ...
  message   : Error creating bean with name 'setterA': Requested bean is currently in creation: ...
```

`doCreateBean` only registers the early factory when

```java
mbd.isSingleton() && this.allowCircularReferences && isSingletonCurrentlyInCreation(beanName)
```

With the flag off, step 1 of section 3 adds no factory, so step 3 finds nothing and the setter
cycle fails exactly like a constructor cycle. The difference is that here both constructors did
run (both objects exist, they're just never finished). Test:
`setterCycleFailsWhenCircularReferencesAreDisallowed`.

**Spring Boot** (my addition): since Boot 2.6, `spring.main.allow-circular-references` defaults to
`false`, and Boot calls this setter on the bean factory. So **in a Boot app every cycle fails at
startup**, setter and field cycles included. Boot's failure analyzer then prints a box headed
"The dependencies of some of the beans in the application context form a cycle", which lists the
loop. You can set the property to `true` to get the plain-Spring behaviour back, but Boot treats
that as a last resort, and so should you.

## 5. A mixed cycle: the order of creation decides

`CtorSide(SetterSide)` uses its constructor; `SetterSide.setCtorSide(CtorSide)` uses a setter. Same
two classes, only the registration order differs:

```
-- ctorSide created first:
  SetterSide() constructed
refresh() FAILED
  ...
  message   : Error creating bean with name 'ctorSide': Requested bean is currently in creation: ...
-- setterSide created first:
  SetterSide() constructed
  CtorSide(SetterSide) constructed
  SetterSide.setCtorSide(CtorSide) injected
refresh() OK
```

- **`ctorSide` first**: it's inside its constructor waiting for `SetterSide`. `SetterSide` gets
  constructed, then its setter asks for `ctorSide`, which has no early reference yet. Fail.
- **`setterSide` first**: `SetterSide()` returns, so `setterSide` has an early reference. Its
  setter asks for `ctorSide`, whose constructor asks for `setterSide` and gets the early one.
  `CtorSide` finishes, then the setter gets it. Works.

The rule: **a cycle can be broken only if the bean the loop comes back to has already left its
constructor.** Which bean that is depends on creation order. Here the order is the registration
order. In a real app (my addition), it's the order of component scanning and `@Bean` methods,
which you don't normally control, so renaming a class or moving a package can turn a working app
into one that fails at startup. That's a reason not to rely on mixed cycles at all. Tests:
`mixedCycleFailsWhenTheConstructorSideIsCreatedFirst`, `mixedCycleWorksWhenTheSetterSideIsCreatedFirst`.

## 6. Fixing a constructor cycle without giving up constructors

### a) `@Lazy` on the parameter

```java
public LazyA(@Lazy LazyB b) { ... }
```

```
-- @Lazy:
  LazyA(@Lazy LazyB) constructed, got LazyB$$SpringCGLIB$$0
  LazyB(LazyA) constructed
a.getB() is a proxy       : true
a.getB().hello()          : hello from LazyB
a.getB().getA() == a      : true
```

For a `@Lazy` injection point, `ContextAnnotationAutowireCandidateResolver` doesn't look up the bean
at all. It builds a **lazy-resolution proxy** (CGLIB here, because `LazyB` is a class; a JDK proxy for
an interface) whose methods call `getBean(LazyB.class)` on first use. So `LazyA`'s constructor
returns without touching `lazyB`, and the loop is gone. `LazyB` is still a normal eager singleton,
which is why it's constructed during `refresh()`, right after `LazyA`, and gets the finished `LazyA`.

Note `@Lazy` on the **parameter**. `@Lazy` on the `LazyB` *class* only delays creating `lazyB`
itself; it doesn't help when `LazyA` needs it in its constructor. Also, `a.getB()` is the proxy,
not the bean: `a.getB() == ctx.getBean(LazyB.class)` is `false` (see the test
`lazyBreaksAConstructorCycle`). Code that compares instances or checks `getClass()` will notice.

### b) `ObjectProvider`

```java
public ProviderA(ObjectProvider<ProviderB> b) { this.b = b; }
public ProviderB getB() { return b.getObject(); }
```

```
-- ObjectProvider:
  ProviderA(ObjectProvider<ProviderB>) constructed
  ProviderB(ProviderA) constructed
a.getB() == bean providerB: true
a.getB().getA() == a      : true
```

The constructor gets a handle, not the bean, so nothing is resolved during construction. Unlike
`@Lazy`, `getObject()` returns the real bean (no proxy), and the lookup is visible in the code.
Never call `getObject()` inside the constructor: that brings the cycle back. Test:
`objectProviderBreaksAConstructorCycle`.

### Which fix to choose

| Fix | Cost | Use when |
|---|---|---|
| Redesign: move the shared logic into a third bean, or decouple with an event (`ApplicationEventPublisher`) | a refactor | almost always: a cycle usually means two classes each do half of one job |
| `ObjectProvider<T>` | the dependency is no longer a plain field | you want explicit, late lookup with the real object |
| `@Lazy` on the parameter | a proxy; instance checks differ | you can't change the other class's design right now |
| Setter or field injection on one side | half-built beans (section 3); fails in Boot by default (section 4) | plain Spring, legacy code, as the docs' last resort |

## 7. The trap: a setter cycle plus a proxy

A `BeanPostProcessor` may return a **different object** (a proxy) from `postProcessAfterInitialization`.
That's how `@Transactional`, `@Async`, `@Cacheable` and aspects work. In a cycle, though, the other
bean already received the **raw** early reference in step 3 of section 3, before the proxy existed.

### a) A post-processor that only wraps after init

[LateWrapper](src/main/java/dev/shermuhammad/ioc/bpp/LateWrapper.java) wraps `payment` after init and
ignores early references. On a bare `DefaultListableBeanFactory`, `getBean("payment")` fails (test
`lateWrappingFailsOnABareFactory`):

```
Bean with name 'payment' has been injected into other beans [ledger] in its raw version as part of
a circular reference, but has eventually been wrapped. This means that said other beans do not use
the final version of the bean. ...
```

That's the **raw-version check** at the end of `doCreateBean`: if an early reference was handed
out, and initialization returned a different object, and some bean depends on this one, Spring
throws rather than leave `ledger` holding an object that bypasses the proxy. (Turning the check off
is possible with `setAllowRawInjectionDespiteWrapping(true)`, but then `ledger` really does call the
raw bean, without transactions or whatever the proxy adds.)

In an `ApplicationContext`, the same beans gave this:

```
-- plain BeanPostProcessor that wraps after init:
  LateWrapper: wrapping payment after init
  LateWrapper: wrapping payment after init
refresh() OK (the first failure was only logged at INFO)
getBean(payment) is proxy : true
ledger holds that proxy   : true
```

and this on standard error:

```
INFO: Bean 'payment' marked for pre-instantiation (not lazy-init) but currently initialized by other
thread - skipping it in mainline thread
```

**This is version-specific.** Since **Spring Framework 6.2.3**, `DefaultListableBeanFactory.preInstantiateSingleton`
catches `BeanCurrentlyInCreationException` and logs it at INFO (the catch is meant for beans being
created by another thread; 6.2.0–6.2.2 and 6.1 don't have it, there `refresh()` fails). Here the
exception has nothing to do with threads, but it gets caught anyway. What happens next:

1. The failed `payment` is destroyed, and destroying a bean also destroys the beans that depend on
   it, so the finished `ledger` is thrown away too. That's why "wrapping payment" prints twice.
2. Pre-instantiation moves on to `ledger`, which is now created **first**: `ledger` gets an early
   reference, `payment` is created normally (nobody asked for it early), gets wrapped, and `ledger`
   receives the proxy.

So the app starts and is correct, but **only because the retry happened to resolve the loop the
other way round**, and the only sign is an INFO line that talks about threads. Test:
`lateWrappingIsRetriedDuringRefresh`. Don't depend on this; a `getBean` outside pre-instantiation
(a lazy bean, a bare factory) still throws.

### b) A post-processor that handles early references

[EarlyWrapper](src/main/java/dev/shermuhammad/ioc/bpp/EarlyWrapper.java) is a
`SmartInstantiationAwareBeanPostProcessor`. It wraps in `getEarlyBeanReference`, remembers that, and
returns the raw bean from `postProcessAfterInitialization`:

```
-- SmartInstantiationAwareBeanPostProcessor that also wraps the early reference:
  EarlyWrapper: early reference to payment requested, wrapping now
  EarlyWrapper: payment already wrapped early, returning raw bean
getBean(payment) is proxy : true
ledger holds that proxy   : true
```

Because after-init returned the same object it was given (`exposedObject == bean`), `doCreateBean`
replaces it with the early reference, so the container registers the proxy as the singleton and
`ledger` already holds that same proxy. Test: `earlyAwareWrappingKeepsOneVersion`.

This is exactly what Spring's `AbstractAutoProxyCreator` does (my addition), and it's behind
`@Transactional`, `@Cacheable` and `@Aspect` proxies. That's why those usually survive a setter
cycle in plain Spring. `@Async` is the classic exception: `AsyncAnnotationBeanPostProcessor` wraps
only after init, so `@Async` on a bean in a cycle is the usual way people meet the raw-version error.

## 8. Prototype cycles always fail

Early references exist only for singletons (the `mbd.isSingleton()` in the condition of section 4).
For prototypes, `doGetBean` keeps a per-thread set of prototypes currently in creation
(`isPrototypeCurrentlyInCreation`) and throws as soon as a name repeats. So two prototype beans in a
setter cycle fail on the first `getBean`, with the same "Requested bean is currently in creation"
message. Test: `prototypeCycleAlwaysFails`. That makes sense: every `getBean` of a prototype makes a
new object, so A → B → A would mean an endless chain of new As and Bs.

A cycle between a singleton and a prototype is different: when the singleton is created during
`refresh()`, the loop comes back to the singleton, which has an early reference, so it works.

---

## Summary

| Situation | Plain Spring 7.1.0 | Spring Boot (default) |
|---|---|---|
| Constructor ↔ constructor | `BeanCurrentlyInCreationException` | fails |
| Setter/field ↔ setter/field | works; one bean sees the other half-built | fails (`allow-circular-references=false`) |
| Constructor ↔ setter | works only if the setter side is created first | fails |
| Constructor with `@Lazy` parameter | works; holds a proxy | works |
| Constructor with `ObjectProvider<T>` | works; real bean on `getObject()` | works |
| Setter cycle + BPP that wraps after init only | bare factory: "raw version" error; `refresh()` since 6.2.3: logged at INFO, retried | fails (cycle) |
| Setter cycle + `SmartInstantiationAwareBeanPostProcessor` | works; both sides use the proxy | fails (cycle) |
| Prototype ↔ prototype | always fails | fails |

## Pitfalls (beyond the docs)

- **Half-built beans in init callbacks.** In a setter cycle, the bean that finishes first runs its
  `@PostConstruct`/`afterPropertiesSet()` while holding an unfinished partner (section 3). If that
  callback calls the partner, it may see `null` fields or skipped setup. Nothing fails; it's just wrong.
- **Startup depends on bean order.** Mixed cycles (section 5) work or fail depending on which bean is
  created first. A harmless-looking rename can break startup in plain Spring.
- **Upgrading to Boot (or Boot 2.6+) breaks old cycles.** Code that relied on setter or field cycles
  fails at startup once `allow-circular-references` defaults to `false`. Fix the design rather than
  flipping the property.
- **`@Async` in a cycle.** Its post-processor wraps only after init, which leads to the "raw version"
  error (section 7). `@Transactional` usually doesn't, because the auto-proxy creator handles early
  references.
- **A misleading INFO line.** Since 6.2.3, a `BeanCurrentlyInCreationException` during
  pre-instantiation is logged as "currently initialized by other thread" even in a single-threaded
  app. If you see it, look for a cycle.
- **`@Lazy` proxies leak.** The injected object isn't the bean: `==`, `getClass()` and `final` methods
  (which CGLIB can't intercept) behave differently.

## Things to try

1. **Field injection.** Replace the setters in `SetterA`/`SetterB` with `@Autowired` fields. Predict
   whether section 2 still works and whether the `>>` line still appears, then run.
2. **Swap the order in section 2.** Register `setterB` before `setterA`. Predict which bean gets the
   `>>` early reference line and which `afterPropertiesSet()` sees `null`, then check.
3. **Three beans.** Add a `SetterC`, and make the cycle A → B → C → A. Predict how many `>>` lines
   print and in which order the three `afterPropertiesSet()` lines appear.
4. **Make `@Lazy` fail.** Move `@Lazy` from `LazyA`'s constructor parameter to the `LazyB` class
   (`@Lazy public class LazyB`). Predict whether section 5 still works, then explain the result with
   section 6a.
5. **Find the 6.2.3 change.** Change the Spring version in `buildSrc` to `6.2.2`, run the test
   `lateWrappingIsRetriedDuringRefresh`, and read the failure. Then try `6.2.3`.

## References

- [Dependencies: Dependency Resolution Process (incl. "Circular dependencies")](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html#beans-dependency-resolution)
- [Lazy-initialized Beans](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-lazy-init.html)
- [Container Extension Points (`BeanPostProcessor`)](https://docs.spring.io/spring-framework/reference/core/beans/factory-extension.html)
- [`BeanCurrentlyInCreationException` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/BeanCurrentlyInCreationException.html)
- [`AbstractAutowireCapableBeanFactory` Javadoc (`setAllowCircularReferences`, `setAllowRawInjectionDespiteWrapping`)](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.html)
- [`SmartInstantiationAwareBeanPostProcessor` Javadoc (`getEarlyBeanReference`)](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/SmartInstantiationAwareBeanPostProcessor.html)
- [`ObjectProvider` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/ObjectProvider.html)
- [Spring Boot 2.6 release notes: circular references prohibited by default](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-2.6-Release-Notes#circular-references-prohibited-by-default)

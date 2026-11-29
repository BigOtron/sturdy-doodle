# Autowiring collaborators: who picks the dependency, and how to hide a bean from the search

Every injection answers two independent questions: **where** the dependency enters the object
(constructor, setter or field) and **who decides** what goes in (you, explicitly, or the container,
by searching). This module puts the two side by side with two beans of the same type, then
switches to a bare `DefaultListableBeanFactory` and plain JavaBeans with no annotations, so that
the only autowiring that can happen is the old **definition-level autowire mode** the reference
docs describe (`no`, `byName`, `byType`, `constructor`). It ends with the two flags that take a
bean out of the search: `autowireCandidate = false` and, since 6.2, `defaultCandidate = false`.

It shows:

- that **explicit wiring** (a `@Bean` method calling `new X(repo())`, or a `RuntimeBeanReference`
  on a definition) is a **lookup by name**, so two beans of the same type are no problem;
- that **autowiring** searches **by type**, fails on ambiguity, and is narrowed by `@Qualifier`
  the same way for constructors, setters and fields;
- that annotation autowiring has **nothing to do with the autowire mode**: the definitions say
  `AUTOWIRE_NO`;
- the twist: a **`@Bean` method parameter is autowired**, and its name only helps if the code was
  compiled with **`-parameters`** (this build doesn't, so it fails);
- each **autowire mode** on a plain `Car`: what `byName` and `byType` fill in, that simple types
  are never autowired, that `byType` collects `List`s, that ambiguity is fatal, and that an
  **explicit property beats autowiring**;
- that **`autowireCandidate = false`** hides a bean from **type-based** lookup only: `byName`
  still injects it, `getBean("name")` and `getBeansOfType` still see it, and the trap: the
  `@Autowired` **field-name fallback does not** bypass it;
- that **`defaultCandidate = false`** beans are injected **only where their qualifier is asked
  for**, and don't count at all for plain injection points.

The reference docs explain the autowire modes with XML (`autowire="byType"`,
`autowire-candidate="false"`). This module sets the same properties on bean definitions in Java
and uses annotations everywhere else; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests. No extra dependencies.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: one small context or bare factory per scenario; prints what got injected, or why the startup failed. |
| [Garage](src/main/java/dev/shermuhammad/ioc/Garage.java) | Builds the bare factories for the autowire-mode scenarios: `engine`, `fmRadio`, a `String` bean `model`, two speakers, and `car`/`truck` with a given mode. |
| [Car](src/main/java/dev/shermuhammad/ioc/beans/garage/Car.java) | A plain JavaBean with setters for `engine`, `radio`, `model` (a `String`) and `speakers` (a `List`). No annotations. Each setter prints when it's called. |
| [Truck](src/main/java/dev/shermuhammad/ioc/beans/garage/Truck.java) | One constructor `Truck(Engine)`, no annotations. Used with `AUTOWIRE_CONSTRUCTOR`. |
| [Engine](src/main/java/dev/shermuhammad/ioc/beans/garage/Engine.java), [Radio](src/main/java/dev/shermuhammad/ioc/beans/garage/Radio.java), [Speaker](src/main/java/dev/shermuhammad/ioc/beans/garage/Speaker.java) | Collaborators of `Car`/`Truck`. |
| [OrderRepo](src/main/java/dev/shermuhammad/ioc/beans/order/OrderRepo.java) | The type there are two (or more) beans of. Prints its name. |
| [CtorService](src/main/java/dev/shermuhammad/ioc/beans/order/CtorService.java) | `CtorService(OrderRepo)`, no annotations. Explicit or autowired depending on how it's registered. |
| [SetterService](src/main/java/dev/shermuhammad/ioc/beans/order/SetterService.java) | `setRepo(OrderRepo)`, no annotations. Used for explicit setter wiring. |
| [QualifiedCtorService](src/main/java/dev/shermuhammad/ioc/beans/order/QualifiedCtorService.java), [AutowiredSetterService](src/main/java/dev/shermuhammad/ioc/beans/order/AutowiredSetterService.java), [AutowiredFieldService](src/main/java/dev/shermuhammad/ioc/beans/order/AutowiredFieldService.java) | The three autowired injection points, each with `@Qualifier("jdbcRepo")`. |
| [AllRepos](src/main/java/dev/shermuhammad/ioc/beans/order/AllRepos.java) | `AllRepos(List<OrderRepo>)`: shows which beans count as candidates. |
| [AuditService](src/main/java/dev/shermuhammad/ioc/beans/order/AuditService.java) | `AuditService(@Qualifier("audit") OrderRepo)`. |
| [NamedFieldService](src/main/java/dev/shermuhammad/ioc/beans/order/NamedFieldService.java) | `@Autowired OrderRepo auditRepo;` The field name matches a hidden bean's name. |
| [TwoReposConfig](src/main/java/dev/shermuhammad/ioc/config/TwoReposConfig.java) | `jdbcRepo`, `memRepo`, and two services wired explicitly to `memRepo`. |
| [ParamNameConfig](src/main/java/dev/shermuhammad/ioc/config/ParamNameConfig.java) | `@Bean CtorService svc(OrderRepo jdbcRepo)`: the twist. |
| [NotACandidateConfig](src/main/java/dev/shermuhammad/ioc/config/NotACandidateConfig.java) | `mainRepo` and `@Bean(autowireCandidate = false) auditRepo`. |
| [DefaultCandidateConfig](src/main/java/dev/shermuhammad/ioc/config/DefaultCandidateConfig.java) | `mainRepo` and `@Bean(defaultCandidate = false) @Qualifier("audit") auditRepo`. |
| [AutowiringTest](src/test/java/dev/shermuhammad/ioc/AutowiringTest.java) | 19 tests: every scenario of `main`, plus a non-candidate bean getting its own dependencies and `@Primary` next to a non-candidate. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:autowiring-collaborators-demo:run
./gradlew :01-ioc-container:autowiring-collaborators-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 (standard output only;
Spring's own `WARNING: Exception encountered during context initialization` lines for the failing
scenarios go to standard error):

```
== 1. Explicit wiring: you name the bean, no type search ==
@Bean new CtorService(memRepo())  -> repo=mem, same as bean 'memRepo'? true
@Bean s.setRepo(memRepo())        -> repo=mem, same as bean 'memRepo'? true
definition property 'repo'        = <jdbcRepo>
RuntimeBeanReference setter       -> repo=jdbc

== 2. Autowiring: Spring searches by type, two candidates ==
refresh() FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'ctorService': Unsatisfied dependency expressed through constructor parameter 0: No qualifying bean of type 'dev.shermuhammad.ioc.beans.order.OrderRepo' available: expected single matching bean but found 2: jdbcRepo,memRepo
constructor @Qualifier("jdbcRepo") -> repo=jdbc
@Autowired setter + @Qualifier     -> repo=jdbc
@Autowired field + @Qualifier      -> repo=jdbc
autowire mode of those definitions = 0 (AUTOWIRE_NO)

== 3. Twist: a @Bean method parameter is autowired ==
parameter names Spring can see on svc(..) = null
refresh() FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'svc' defined in dev.shermuhammad.ioc.config.ParamNameConfig: Unsatisfied dependency expressed through method 'svc' parameter 0: No qualifying bean of type 'dev.shermuhammad.ioc.beans.order.OrderRepo' available: expected single matching bean but found 2: jdbcRepo,memRepo

== 4. Autowire mode NO (the default) on a plain JavaBean ==
Car[engine=null, radio=null, model=null, speakers=null]

== 5. Autowire mode BY_NAME ==
  Car.setEngine(V8)
Car[engine=V8, radio=null, model=null, speakers=null]

== 6. Autowire mode BY_TYPE ==
  Car.setEngine(V8)
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=V8, radio=FM, model=null, speakers=[front, rear]]

== 7. BY_TYPE with two Engine beans ==
FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'car': Unsatisfied dependency expressed through bean property 'engine': No qualifying bean of type 'dev.shermuhammad.ioc.beans.garage.Engine' available: expected single matching bean but found 2: engine,turboEngine

== 8. BY_TYPE with two engines, but 'engine' set explicitly ==
  Car.setEngine(Turbo)
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=Turbo, radio=FM, model=null, speakers=[front, rear]]

== 9. Bean 'engine' with autowireCandidate=false ==
-- BY_TYPE:
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=null, radio=FM, model=null, speakers=[front, rear]]
-- BY_NAME:
  Car.setEngine(V8)
Car[engine=V8, radio=null, model=null, speakers=null]

== 10. Autowire mode CONSTRUCTOR ==
  Truck(V8)
one engine  -> truck.engine=V8
no engine   -> FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'truck': Unsatisfied dependency expressed through constructor parameter 0: No qualifying bean of type 'dev.shermuhammad.ioc.beans.garage.Engine' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}
two engines -> FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'truck': Unsatisfied dependency expressed through constructor parameter 0: No qualifying bean of type 'dev.shermuhammad.ioc.beans.garage.Engine' available: expected single matching bean but found 2: engine,turboEngine

== 11. @Bean(autowireCandidate = false) ==
CtorService(OrderRepo)        -> main
AllRepos(List<OrderRepo>)     -> [main]
getBean("auditRepo")          -> audit
getBean(OrderRepo.class)      -> main
getBeansOfType(OrderRepo)     -> [mainRepo, auditRepo]
getBeanProvider(..).stream()  -> [main, audit]
-- @Autowired OrderRepo auditRepo (field name = bean name):
field auditRepo -> main

== 12. @Bean(defaultCandidate = false) + @Qualifier("audit") ==
CtorService(OrderRepo)                -> main
AuditService(@Qualifier("audit") ..)  -> audit
AllRepos(List<OrderRepo>)             -> [main]
-- the non-default bean is the only OrderRepo:
refresh() FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'ctorService': Unsatisfied dependency expressed through constructor parameter 0: No qualifying bean of type 'dev.shermuhammad.ioc.beans.order.OrderRepo' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}
```

The rest of this README explains every line.

---

## 1. Two questions every injection answers

| | **Explicit** (you pick) | **Autowired** (Spring picks) |
|---|---|---|
| **Constructor** | `new CtorService(memRepo())` in a `@Bean` method | `CtorService(OrderRepo repo)` registered as a bean |
| **Setter** | `s.setRepo(memRepo())` in a `@Bean`, or a `RuntimeBeanReference` property | `@Autowired void setRepo(OrderRepo r)` |
| **Field** | doesn't exist (section 3) | `@Autowired private OrderRepo repo;` |

The rows are the **injection point**: where the value enters the object. The columns are the
**chooser**: whether the configuration names the exact bean, or only says "I need an `OrderRepo`"
and lets the container search. The two are independent, so "constructor injection" alone doesn't
tell you whether autowiring is involved.

Inside the container the two columns are different code paths:

```
explicit                                        autowired
--------                                        ---------
your @Bean method body (plain Java)             DefaultListableBeanFactory.resolveDependency(DependencyDescriptor)
  or                                              └─ doResolveDependency
BeanDefinition.getPropertyValues() /                  ├─ findAutowireCandidates(type)   -> by type, filtered by
getConstructorArgumentValues()                        │                                    isAutowireCandidate(..)
  └─ RuntimeBeanReference("memRepo")                  └─ determineAutowireCandidate     -> @Primary, @Priority, name
       └─ BeanDefinitionValueResolver
            └─ getBean("memRepo")   (by name)   reached from: ConstructorResolver (constructors, @Bean params),
                                                AutowiredAnnotationBeanPostProcessor (@Autowired fields/methods),
                                                autowireByType/autowireByName (definition autowire modes)
```

## 2. Explicit wiring: a lookup by name

[TwoReposConfig](src/main/java/dev/shermuhammad/ioc/config/TwoReposConfig.java) declares two
`OrderRepo` beans and wires two services to `memRepo` by calling the method:

```java
@Bean public CtorService explicitCtorService() { return new CtorService(memRepo()); }

@Bean public SetterService explicitSetterService() {
    var s = new SetterService();
    s.setRepo(memRepo());
    return s;
}
```

```
@Bean new CtorService(memRepo())  -> repo=mem, same as bean 'memRepo'? true
@Bean s.setRepo(memRepo())        -> repo=mem, same as bean 'memRepo'? true
```

No `@Qualifier`, no `@Primary`, and no ambiguity error, because nothing searched by type: your own
Java code chose. "Same as bean" is `true` because a `@Configuration` class is a CGLIB subclass,
and the call `memRepo()` is intercepted and redirected to `getBean("memRepo")`. Explicit wiring
doesn't mean a second object. (With `@Configuration(proxyBeanMethods = false)` or in a
`@Component` class, the same call would create a new, unmanaged `OrderRepo`.)

The programmatic form says the same thing as metadata:

```java
ctx.registerBean("refSetterService", SetterService.class,
        bd -> bd.getPropertyValues().add("repo", new RuntimeBeanReference("jdbcRepo")));
```

```
definition property 'repo'        = <jdbcRepo>
RuntimeBeanReference setter       -> repo=jdbc
```

`<jdbcRepo>` is how a `RuntimeBeanReference` prints itself. During `populateBean`,
`BeanDefinitionValueResolver` turns it into `getBean("jdbcRepo")` and `BeanWrapper` calls
`setRepo(..)` with the result. This is exactly what XML's `<property name="repo" ref="jdbcRepo"/>`
compiles to.

## 3. Autowiring: a search by type

The same class `CtorService`, now registered as a bean instead of constructed by you:

```java
ctx.registerBean("ctorService", CtorService.class);
```

```
refresh() FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'ctorService': Unsatisfied dependency expressed through constructor parameter 0: No qualifying bean of type '...OrderRepo' available: expected single matching bean but found 2: jdbcRepo,memRepo
```

A class with a single constructor needs no `@Autowired`: `ConstructorResolver.autowireConstructor`
resolves each parameter with `resolveDependency`. `findAutowireCandidates` returns both repos, and
`determineAutowireCandidate` finds no `@Primary`, no `@Priority` and no parameter name it can use
(see the next section), so it refuses to guess. The cause is a `NoUniqueBeanDefinitionException`
(`anAutowiredConstructorWithTwoCandidatesFails`).

A qualifier fixes it, and it works identically for all three injection points:

```
constructor @Qualifier("jdbcRepo") -> repo=jdbc
@Autowired setter + @Qualifier     -> repo=jdbc
@Autowired field + @Qualifier      -> repo=jdbc
autowire mode of those definitions = 0 (AUTOWIRE_NO)
```

The last line is the important one. **Annotation-driven autowiring isn't an autowire mode.** The
definitions say `AUTOWIRE_NO`, and the injection still happens, because it's done by
`AutowiredAnnotationBeanPostProcessor` (registered by `AnnotationConfigApplicationContext` through
`AnnotationConfigUtils.registerAnnotationConfigProcessors`). In `populateBean` its
`postProcessProperties` runs **after** the mode-based `autowireByName`/`autowireByType` step,
regardless of the mode. Fields can only be injected this way: a definition's `PropertyValues` are
applied through **setters** (JavaBeans properties), so there's no way to say "write this private
field" explicitly. That's why the "explicit + field" cell in section 1 is empty.

## 4. The twist: a `@Bean` method parameter is autowired

```java
@Bean
public CtorService svc(OrderRepo jdbcRepo) { return new CtorService(jdbcRepo); }
```

Which cell of the table is this? You call the constructor yourself, but **you don't choose the
argument**: Spring calls `svc(..)` through `ConstructorResolver.instantiateUsingFactoryMethod`,
and each parameter of a factory method goes through `resolveDependency`, the same as a
constructor parameter. So it's **autowired**, and the injection point is the method parameter;
your constructor call afterwards is plain Java.

The parameter is named `jdbcRepo`, and `determineAutowireCandidate` would use a matching name as
the last tie-breaker. But:

```
parameter names Spring can see on svc(..) = null
refresh() FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'svc' defined in dev.shermuhammad.ioc.config.ParamNameConfig: Unsatisfied dependency expressed through method 'svc' parameter 0: No qualifying bean of type '...OrderRepo' available: expected single matching bean but found 2: jdbcRepo,memRepo
```

Since **Spring Framework 6.1**, parameter names come only from `-parameters` metadata
(`StandardReflectionParameterNameDiscoverer`). The old fallback that read debug symbols
(`LocalVariableTableParameterNameDiscoverer`) was removed. This build's `java-conventions` plugin
doesn't pass `-parameters` to `javac`, so `DefaultParameterNameDiscoverer` returns `null` and the
name can't break the tie. Field names don't have this problem, because a `Field` always knows
its name (the [collection-injection-demo](../collection-injection-demo) relies on that).

Spring Boot hides this: the Boot Gradle plugin and `spring-boot-starter-parent` both compile with
`-parameters`, so the same code works in a Boot app and fails in a plain Spring build. If you want
it to work everywhere, write `svc(@Qualifier("jdbcRepo") OrderRepo repo)`.

## 5. Autowire modes on a bean definition

These are the four modes in the docs' table. They are an `int` on `AbstractBeanDefinition`
(`setAutowireMode`) with the constants from `AutowireCapableBeanFactory`:

| Constant | Docs' name | What it does |
|---|---|---|
| `AUTOWIRE_NO` (0) | `no` | Nothing. The default for every definition, including scanned and `@Bean` ones. |
| `AUTOWIRE_BY_NAME` (1) | `byName` | For each setter, look for a bean whose **name** equals the property name. |
| `AUTOWIRE_BY_TYPE` (2) | `byType` | For each setter, look for a bean of the property **type**. |
| `AUTOWIRE_CONSTRUCTOR` (3) | `constructor` | Resolve constructor arguments by type. |
| `AUTOWIRE_AUTODETECT` (4) | – | Deprecated since 3.0. Still in 7.1.0, don't use it. |

There's no annotation for them. XML's `autowire="..."` sets the int, and `@Bean(autowire = ..)` used
to, but that attribute was deprecated in 5.1 and is gone: in 7.1.0 `@Bean` only has `name`,
`autowireCandidate`, `defaultCandidate`, `bootstrap`, `initMethod` and `destroyMethod`. To see the
modes you set them on a definition, as [Garage](src/main/java/dev/shermuhammad/ioc/Garage.java)
does:

```java
bf.registerBeanDefinition("car", BeanDefinitionBuilder.genericBeanDefinition(Car.class)
        .setAutowireMode(carAutowireMode).getBeanDefinition());
```

The factory is a bare `DefaultListableBeanFactory`, so there is **no**
`AutowiredAnnotationBeanPostProcessor`. Whatever gets injected into `Car` is the mode's doing. The
beans in it are `engine` (V8), `fmRadio`, a `String` singleton named `model`, `frontSpeaker` and
`rearSpeaker`.

### `no`

```
Car[engine=null, radio=null, model=null, speakers=null]
```

No setter is called. A plain JavaBean with no explicit property values stays empty.

### `byName`

```
  Car.setEngine(V8)
Car[engine=V8, radio=null, model=null, speakers=null]
```

`AbstractAutowireCapableBeanFactory.autowireByName` asks `unsatisfiedNonSimpleProperties(..)` for
the properties to try: those with a setter, **not a simple type**, not already set explicitly,
and not excluded by `ignoreDependencyType`/`ignoreDependencyInterface`. For each one, if
`containsBean(propertyName)`, it calls `getBean(propertyName)`. So:

- `engine` → bean `engine` exists → injected.
- `radio` → there's a `Radio` bean, but it's called `fmRadio` → nothing.
- `speakers` → no bean named `speakers` → nothing.
- `model` → a bean named `model` **does** exist, but `String` is a simple type, so the property
  isn't even considered. That's the docs' "you cannot autowire simple properties", and it's
  **by design**: a configuration string is a value, not a collaborator. Use `@Value` for those.

Nothing failed, and nothing told you three properties were left `null`. `byName` never throws for
a missing bean.

### `byType`

```
  Car.setEngine(V8)
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=V8, radio=FM, model=null, speakers=[front, rear]]
```

`autowireByType` takes the same property list and, for each one, calls `resolveDependency` with an
`AutowireByTypeDependencyDescriptor` (not required, no name). That's the same resolution as
`@Autowired`, minus qualifiers:

- `engine`, `radio` → exactly one bean of the type → injected, names don't matter.
- `speakers` is a `List<Speaker>` → **all** `Speaker` beans, in registration order. Arrays and
  `Map<String, Speaker>` (keys = bean names) work too, as the docs say.
- `model` → simple type, skipped.

The setters run in property-name order (`engine`, `radio`, `speakers`) because
`unsatisfiedNonSimpleProperties` collects names in a `TreeSet`. Notice also that **every** setter
of the class is a target. That's the reason nobody enables this mode any more: add a setter for
some unrelated type to a class, and if a bean of that type happens to exist, it gets injected.

### `byType` with two engines: fatal

```
FAILED: UnsatisfiedDependencyException
  message: Error creating bean with name 'car': Unsatisfied dependency expressed through bean property 'engine': No qualifying bean of type '...Engine' available: expected single matching bean but found 2: engine,turboEngine
```

The descriptor is not required, so **zero** matches means "skip the property". But **two**
matches is an error: `determineAutowireCandidate` finds no primary and no usable name (the
by-type descriptor carries none, so the fact that one bean is called `engine` doesn't help), and
`NoUniqueBeanDefinitionException` is thrown and wrapped. The docs' wording: "If more than one
exists, a fatal exception is thrown".

### Explicit beats autowired

```java
bf.getBeanDefinition("car").getPropertyValues().add("engine", new RuntimeBeanReference("turboEngine"));
```

```
  Car.setEngine(Turbo)
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=Turbo, radio=FM, model=null, speakers=[front, rear]]
```

Still two engines, still `byType`, but no failure. `unsatisfiedNonSimpleProperties` skips every
property that already has an explicit value (`pvs.contains(name)`), so `engine` is never searched
for; the explicit reference is applied, and the other properties are autowired as before. This is
the docs' first limitation, "Explicit dependencies in property and constructor-arg settings always
override autowiring", and it's also why you can mix the two in one definition.

### `constructor`

```
  Truck(V8)
one engine  -> truck.engine=V8
no engine   -> FAILED: UnsatisfiedDependencyException
  message: ... expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}
two engines -> FAILED: UnsatisfiedDependencyException
  message: ... expected single matching bean but found 2: engine,turboEngine
```

With `AUTOWIRE_CONSTRUCTOR`, `createBeanInstance` goes to `ConstructorResolver.autowireConstructor`,
which resolves each argument with a **required** descriptor. So unlike `byType`, **zero** matches
is an error too: "not exactly one bean ... a fatal error is raised". This is the same path an
annotation-configured class with one constructor takes (section 3); the mode just turns it on for
a class Spring wouldn't otherwise autowire, in a bare factory without the annotation
post-processor.

## 6. `autowireCandidate = false`: out of the type search, nothing else

### On the definition, with the autowire modes

```java
bf.getBeanDefinition("engine").setAutowireCandidate(false);
```

```
-- BY_TYPE:
  Car.setRadio(FM)
  Car.setSpeakers([front, rear])
Car[engine=null, radio=FM, model=null, speakers=[front, rear]]
-- BY_NAME:
  Car.setEngine(V8)
Car[engine=V8, radio=null, model=null, speakers=null]
```

`findAutowireCandidates` calls `isAutowireCandidate(name, descriptor)` for every bean of the right
type, and the first thing that checks is `bd.isAutowireCandidate()`. So for `byType` the engine
simply isn't there, and since the descriptor isn't required, the property stays `null`. `byName`
doesn't search: it calls `getBean("engine")`, and **a lookup by name never checks the flag**.
That's what the docs mean by "autowiring by name nevertheless injects a bean if the name matches".
The same goes for explicit references (`RuntimeBeanReference`, `<ref>`) and
`@Resource(name = "..")`.

The flag is about being injected **into others**. The excluded bean is still configured normally:
`aBeanThatIsNotACandidateStillGetsItsOwnDependencies` marks `car` as not a candidate and checks
that `byType` still fills its engine.

### On a `@Bean` method

```java
@Bean public OrderRepo mainRepo() { return new OrderRepo("main"); }

@Bean(autowireCandidate = false)
public OrderRepo auditRepo() { return new OrderRepo("audit"); }
```

```
CtorService(OrderRepo)        -> main
AllRepos(List<OrderRepo>)     -> [main]
getBean("auditRepo")          -> audit
getBean(OrderRepo.class)      -> main
getBeansOfType(OrderRepo)     -> [mainRepo, auditRepo]
getBeanProvider(..).stream()  -> [main, audit]
```

- `CtorService` gets `main` with no `@Primary` and no qualifier: from the injection point's view
  there's only one `OrderRepo`.
- The `List` doesn't contain `audit` either. The flag hides the bean from **all** type-based
  injection, collections included. (`withPrimaryAndANonCandidateTheListHoldsOnlyCandidates` adds
  `@Primary` to `mainRepo` and gets the same `[main]`: `@Primary` only matters when one bean must
  be chosen, never for collections.)
- `getBean("auditRepo")` works: by name.
- `getBean(OrderRepo.class)` returns `main` instead of failing with two beans: when several names
  match, `resolveNamedBean` drops the ones whose definition isn't an autowire candidate.
- But `getBeansOfType` and `getBeanProvider(..).stream()` list **both**. They're plain
  enumerations of the bean registry by type, not dependency resolution, so the flag doesn't apply.
  Code that collects beans this way (some frameworks do) will still see the hidden bean.

### Trap: the field-name fallback respects the flag

```java
@Autowired private OrderRepo auditRepo;   // NamedFieldService
```

```
-- @Autowired OrderRepo auditRepo (field name = bean name):
field auditRepo -> main
```

You might expect the field named `auditRepo` to get the bean named `auditRepo`, the way `byName`
did above. It doesn't: `@Autowired` is **type-based** autowiring, and name matching only comes in
after the candidates are found, as a tie-breaker (`determineAutowireCandidate`) or as the 6.2+
shortcut at the start of `doResolveDependency`, which checks `isAutowireCandidate(..)` before
using the name. Since `auditRepo` isn't a candidate, the only candidate is `main`, and that's what
the field gets, silently. (`theFieldNameFallbackDoesNotBypassAutowireCandidateFalse`.) If you really
want the hidden bean, ask for it by name: `@Resource(name = "auditRepo")` (needs
`jakarta.annotation-api`), `ctx.getBean("auditRepo")`, or explicit wiring.

## 7. `defaultCandidate = false` (6.2+): only for those who ask

```java
@Bean public OrderRepo mainRepo() { return new OrderRepo("main"); }

@Bean(defaultCandidate = false)
@Qualifier("audit")
public OrderRepo auditRepo() { return new OrderRepo("audit"); }
```

```
CtorService(OrderRepo)                -> main
AuditService(@Qualifier("audit") ..)  -> audit
AllRepos(List<OrderRepo>)             -> [main]
```

`autowireCandidate = false` removes a bean from type-based injection everywhere.
`defaultCandidate = false` (new in **Spring Framework 6.2**, `AbstractBeanDefinition.setDefaultCandidate`)
removes it only from injection points that ask for the **type alone**. An injection point that
carries a matching qualifier still gets it:

| Flag on `auditRepo` | `OrderRepo r` | `@Qualifier("audit") OrderRepo r` | `List<OrderRepo>` | `getBean("auditRepo")` |
|---|---|---|---|---|
| none (two beans) | ❌ ambiguous | ✅ audit | [main, audit] | ✅ |
| `autowireCandidate = false` | ✅ main | ❌ never by type | [main] | ✅ |
| `defaultCandidate = false` | ✅ main | ✅ audit | [main] | ✅ |

Under the hood, `bd.isAutowireCandidate()` passes, so the bean reaches the candidate resolver
(`QualifierAnnotationAutowireCandidateResolver`). For a bean that isn't a default candidate, the
resolver accepts it only if the injection point has a qualifier and that qualifier matches the
bean. A plain `OrderRepo` parameter has none, so `audit` is dropped.

That also means a non-default bean **can't satisfy a plain injection point on its own**:

```
-- the non-default bean is the only OrderRepo:
refresh() FAILED: UnsatisfiedDependencyException
  message: ... expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {}
```

That's the intent. It's for **restricted delegates**: a second `DataSource`, `RestClient` or
`ObjectMapper` used by one specific component. Marking it `defaultCandidate = false` keeps it from
competing with the main bean everywhere else, so you don't need `@Primary` on the main one
(which would be a global decision made for a local reason).

---

## Summary

| Situation | Behaviour |
|---|---|
| `@Bean` method calls `new X(repo())` | Explicit; `repo()` returns the shared bean (CGLIB). No type search. |
| `RuntimeBeanReference("x")` / `<ref>` | Explicit; `getBean("x")` by name. |
| Single constructor, `@Autowired`, `@Bean` method parameter | Autowired by type; ambiguity → `NoUniqueBeanDefinitionException`. |
| Parameter name as tie-breaker | Needs `-parameters` (6.1+). Field names always work. |
| Annotation autowiring | Runs with `AUTOWIRE_NO`; done by `AutowiredAnnotationBeanPostProcessor`. |
| `byName` | Setter property name = bean name; missing → skipped. |
| `byType` | Every setter with one matching bean; none → skipped; two → fatal; collections get all. |
| `constructor` | Constructor args by type; not exactly one → fatal. |
| Simple types (`String`, primitives, `Class`, ...) | Never autowired by the modes. |
| Explicit property value + autowire mode | Explicit wins; that property isn't searched. |
| `autowireCandidate = false` | Hidden from type-based injection (incl. lists and the field-name fallback). Still found by name and by `getBeansOfType`. Still gets its own dependencies. |
| `defaultCandidate = false` (6.2+) | Only injected where a matching qualifier is requested; excluded from plain lists. |

## Pitfalls (beyond the docs)

- **"Constructor injection" isn't "explicit".** A single-constructor `@Component` is autowired;
  it fails on ambiguity just like a field. The only thing explicit about a `@Bean` method is the
  body you write; its parameters are autowired.
- **Plain Spring vs Boot behaves differently on parameter names.** Code that relies on
  `svc(OrderRepo jdbcRepo)` picking `jdbcRepo` works in Boot (the build plugins add
  `-parameters`) and breaks in a plain Gradle/Maven build. In 6.1+ it doesn't even log a
  warning; you just get the ambiguity error. Prefer `@Qualifier`, or add `-parameters` yourself:
  `tasks.withType<JavaCompile> { options.compilerArgs.add("-parameters") }`.
- **`autowireCandidate = false` can switch an injection silently.** With two repos, a field named
  `auditRepo` used to get the audit repo by name. Mark that bean as not a candidate and the same
  field quietly receives `mainRepo` instead of failing (section 6). Search for injection points
  named like the bean before flipping the flag.
- **The flag doesn't hide a bean from enumeration.** `getBeansOfType`,
  `getBeanProvider(..).stream()` and `getBeanNamesForType` still see it. If a framework collects
  "all `Filter` beans" that way, your hidden bean still gets registered.
- **Mode-based autowiring is invisible.** Nothing in `Car` says it's injected. With `byType` a new
  setter can start receiving a bean the day someone adds one to the context. That's why
  `AUTOWIRE_NO` is the default and the docs recommend against changing it for larger systems.
  You'll still meet the modes inside frameworks: `AutowireCapableBeanFactory.createBean(Class,
  autowireMode, ..)` and `autowireBeanProperties(..)` take them, and some test and integration frameworks use them to wire
  objects they create themselves.

## Things to try

1. **Turn on `-parameters`.** Add
   `tasks.withType<JavaCompile> { options.compilerArgs.add("-parameters") }` to this module's
   `build.gradle.kts`. Predict sections 3 and 4 of the output, run, and fix the test
   `aBeanMethodParameterIsAutowiredAndItsNameIsInvisibleWithoutDashParameters` to match. Does
   `CtorService` registered with `registerBean` (section 2's failure) change too? Why not? (Its
   parameter is called `repo`.)
2. **Two radios.** In `Garage.withCar`, register a second `Radio` and rename the first bean from
   `fmRadio` to `radio`. Predict `byName` and `byType`. Then make `Car.setRadios(Map<String, Radio>)`
   and predict its keys.
3. **`byType` plus an annotation.** Put `@Autowired` on `Car.setEngine` and register an
   `AutowiredAnnotationBeanPostProcessor` in the bare factory
   (`bf.addBeanPostProcessor(..)` with `setBeanFactory(bf)`). With mode `BY_TYPE` and one engine,
   how many times is `Car.setEngine` printed? Which step calls it first?
4. **`getBean(Class)` with only a hidden bean.** Register only `auditRepo` with
   `autowireCandidate = false`. Predict `ctx.getBean(OrderRepo.class)`, then try `defaultCandidate
   = false` instead. Does a lookup behave like injection here?
5. **A qualified list.** Add `AuditRepos(@Qualifier("audit") List<OrderRepo> repos)` with
   `DefaultCandidateConfig`. Predict the contents, then add a third bean
   `@Bean @Qualifier("audit") OrderRepo archiveRepo()` without the flag and predict again.

## References

- [Autowiring Collaborators](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-autowire.html)
  (reference docs, XML examples)
- [Using `@Autowired`](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html)
  and [Fine-tuning with qualifiers](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired-qualifiers.html)
- [`@Bean` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/Bean.html)
  (`autowireCandidate`, `defaultCandidate`)
- [`AutowireCapableBeanFactory` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/AutowireCapableBeanFactory.html)
  (the `AUTOWIRE_*` constants)
- [`AbstractBeanDefinition` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/AbstractBeanDefinition.html)
  (`setAutowireMode`, `setAutowireCandidate`, `setDefaultCandidate`)
- [`DefaultListableBeanFactory#resolveDependency` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultListableBeanFactory.html)
- [Spring Framework 6.1 release notes: parameter name retention](https://github.com/spring-projects/spring-framework/wiki/Upgrading-to-Spring-Framework-6.x#parameter-name-retention)

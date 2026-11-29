# Instantiating Beans: how Spring decides which constructor (or method) makes your bean

The short version: **Spring makes a bean by calling a constructor, or by calling a method that
returns it.** This module registers a handful of tiny classes with an
`AnnotationConfigApplicationContext`, makes every constructor print when it runs, and so shows
exactly which constructor Spring chose and why. It also shows how a nested class's name has to be
written when the container gets it as a `String`.

It shows:

- that a class with **one constructor** is created through it, with no `@Autowired` needed;
- the trap: with **several constructors and none marked**, Spring silently uses the **no-arg one**,
  so the dependency is never injected;
- that an **`@Autowired` constructor** beats the no-arg one;
- that several constructors with **no no-arg fallback** make startup fail with
  `No default constructor found`;
- that a **private constructor** is fine;
- the second way to make a bean, a **`@Bean` factory method**;
- how **nested class names** given as Strings resolve: `$` always works, a `.` only works for the last level.

The reference docs explain this section with XML examples. This module uses annotation and Java
config only; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the test.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: part 1 starts a context with all the beans and prints which constructors ran; part 2 registers beans by class name String. |
| [Repo](src/main/java/dev/shermuhammad/ioc/beans/Repo.java) | The dependency every other bean wants. |
| [OneConstructor](src/main/java/dev/shermuhammad/ioc/beans/OneConstructor.java) | One constructor `(Repo)`, no annotation. |
| [NoArgWins](src/main/java/dev/shermuhammad/ioc/beans/NoArgWins.java) | Two constructors `()` and `(Repo)`, none marked. The trap. |
| [MarkedWins](src/main/java/dev/shermuhammad/ioc/beans/MarkedWins.java) | Two constructors, `(Repo)` marked `@Autowired`. |
| [NoChoice](src/main/java/dev/shermuhammad/ioc/beans/NoChoice.java) | Two constructors with parameters, none marked, no no-arg one. Fails; used only by the test. |
| [PrivateConstructor](src/main/java/dev/shermuhammad/ioc/beans/PrivateConstructor.java) | Its only constructor is `private`. |
| [Clock](src/main/java/dev/shermuhammad/ioc/beans/Clock.java) / [ClockConfig](src/main/java/dev/shermuhammad/ioc/config/ClockConfig.java) | A bean made by a `@Bean` method instead of a constructor call by Spring. |
| [Outer](src/main/java/dev/shermuhammad/ioc/beans/Outer.java) | Nested static classes `Outer.Mid` and `Outer.Mid.Deep`, for the class-name part. |
| [BeanInstantiationTest](src/test/java/dev/shermuhammad/ioc/BeanInstantiationTest.java) | Asserts each rule above, including the failing cases. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:bean-instantiation-demo:run
./gradlew :01-ioc-container:bean-instantiation-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0:

```
== 1. Constructors and @Bean methods ==
  Repo()                      created
  OneConstructor(Repo)        created
  NoArgWins()                 created
  MarkedWins(Repo)            created
  PrivateConstructor()        created (private)
  ClockConfig.clock()         called
context started
OneConstructor got repo? true
NoArgWins got repo?      false
MarkedWins got repo?     true
clock zone               = UTC

== 2. Nested class names as Strings ==
dev.shermuhammad.ioc.beans.Outer$Mid          -> created Mid
dev.shermuhammad.ioc.beans.Outer.Mid          -> created Mid
dev.shermuhammad.ioc.beans.Outer$Mid$Deep     -> created Deep
dev.shermuhammad.ioc.beans.Outer$Mid.Deep     -> created Deep
Nov 29, 2026 8:39:13 AM org.springframework.context.annotation.AnnotationConfigApplicationContext refresh
WARNING: Exception encountered during context initialization - cancelling refresh attempt: org.springframework.beans.factory.CannotLoadBeanClassException: Cannot find class [dev.shermuhammad.ioc.beans.Outer.Mid.Deep] for bean with name 'nested'
dev.shermuhammad.ioc.beans.Outer.Mid.Deep     -> CannotLoadBeanClassException
```

The `WARNING` lines are logged by the context itself when `refresh()` fails, before the exception
reaches `App`. The rest of this README explains every line.

---

## 1. The two ways a bean gets made

Every bean definition says, in the end, one of two things:

| How | You write | Spring does |
|---|---|---|
| **Constructor** | `@Component` on a class (or `register(MyClass.class)`) | picks one constructor and calls it |
| **Factory method** | a `@Bean` method in a `@Configuration` class | calls the method and keeps what it returns |

A third, programmatic option is an **instance supplier**:
`ctx.registerBean(Repo.class, () -> new Repo())`. Spring calls your lambda and does no constructor
choosing at all. The hierarchical demo uses this through `RootBeanDefinition(Class, Supplier)`.

Inside the container all three meet in one method,
`AbstractAutowireCapableBeanFactory.createBeanInstance`. Simplified from the 7.1.0 source, it checks
them in this order:

```txt
createBeanInstance(beanName, mbd):
    beanClass = resolveBeanClass(mbd)                 // String name -> Class (section 6)
    1. instance supplier set?   → call it             // registerBean(Class, Supplier)
    2. factory method set?      → call it             // @Bean methods
    3. already resolved before? → reuse that choice   // cached on the definition, e.g. prototypes
    4. ctors = ask SmartInstantiationAwareBeanPostProcessors
               (AutowiredAnnotationBeanPostProcessor) for candidate constructors
       ctors != null (or explicit constructor args) → autowireConstructor(ctors)
    5. preferred constructors on the definition?    → autowireConstructor(them)
    6. otherwise                                    → instantiateBean: the no-arg constructor
```

Step 4 is where every rule in sections 2–5 comes from. `AutowiredAnnotationBeanPostProcessor` is
registered by `AnnotationConfigApplicationContext` (and by component scanning, and so by every
Spring Boot app). It looks at the class's constructors and returns either a list of candidates or
`null`. **`null` means "no opinion", and then Spring falls through to the no-arg constructor.**

The rules it applies (from `determineCandidateConstructors`, 7.1.0):

| Constructors on the class | Candidates returned | Result |
|---|---|---|
| one, with parameters | that one | it is used (section 2) |
| one `@Autowired` (required) | that one | it is used (section 4) |
| several, none `@Autowired` | `null` | no-arg constructor, or failure if there is none (sections 3, 5) |
| only a no-arg one | `null` | no-arg constructor |
| two `@Autowired(required = true)` | — | `BeanCreationException`: "Invalid autowire-marked constructor" |

---

## 2. One constructor: no `@Autowired` needed

```java
@Component
public class OneConstructor {
    public OneConstructor(Repo repo) { ... }
}
```

```
  Repo()                      created
  OneConstructor(Repo)        created
...
OneConstructor got repo? true
```

The class has exactly one constructor and it has parameters, so the post-processor returns it as the
only candidate (the `rawCandidates.length == 1 && getParameterCount() > 0` branch). Spring then
resolves each parameter like an `@Autowired` field: by type, then qualifiers and parameter name.
`Repo` is created first because `OneConstructor` needs it.

This is why constructor injection with a single constructor needs no annotation, and why it is the
recommended style: the dependency is `final`, and the object can't exist without it.

---

## 3. The trap: several constructors, none marked

```java
@Component
public class NoArgWins {
    public NoArgWins() { ... }
    public NoArgWins(Repo repo) { ... }
}
```

```
  NoArgWins()                 created
...
NoArgWins got repo?      false
```

Spring does **not** pick "the biggest constructor it can satisfy". With more than one constructor
and no `@Autowired`, the post-processor returns `null`, steps 4 and 5 are skipped, and step 6 calls
the no-arg constructor. `repo` stays `null`. There is no warning; you find out at the first
`NullPointerException`.

This is the most common way to lose an injection in real code: a class had one constructor, someone
added a no-arg one (for a test, a framework, or a serializer), and injection quietly stopped.

---

## 4. Several constructors, one marked `@Autowired`

```java
@Component
public class MarkedWins {
    public MarkedWins() { ... }
    @Autowired
    public MarkedWins(Repo repo) { ... }
}
```

```
  MarkedWins(Repo)            created
...
MarkedWins got repo?     true
```

The marked constructor is returned as the candidate, so Spring uses it, and the no-arg constructor
never runs. Only one constructor may be marked `@Autowired` with the default `required = true`. You
can mark several with `@Autowired(required = false)`; Spring then uses the one with the most
parameters it can satisfy, falling back to the no-arg constructor.

---

## 5. Several constructors, nothing to fall back to

```java
@Component
public class NoChoice {
    public NoChoice(Repo repo) { }
    public NoChoice(Repo repo, OneConstructor other) { }
}
```

`App` doesn't register this one. The test does, in `twoConstructorsWithoutNoArgOneFail`:

```
Error creating bean with name 'noChoice': Failed to instantiate
[dev.shermuhammad.ioc.beans.NoChoice]: No default constructor found
```

Same path as section 3: no candidates, so step 6 looks for a no-arg constructor and there isn't one.
The exception is a `BeanCreationException` whose cause is a `BeanInstantiationException`. The message
is misleading: the real problem is not the missing default constructor but the missing
`@Autowired`. Mark the constructor you want, or delete the other one.

---

## 6. A private constructor works

```java
@Component
public class PrivateConstructor {
    private PrivateConstructor() { ... }
}
```

```
  PrivateConstructor()        created (private)
```

`BeanUtils.instantiateClass` calls `ReflectionUtils.makeAccessible` on the constructor before
invoking it, so `private` or package-private constructors don't stop Spring. The same goes for
non-public classes. (`createBeanInstance` checks `isNonPublicAccessAllowed()` on the definition, but
that is `true` by default.) The class must still not be abstract, and a nested class must be
`static`, because an inner class needs an outer instance.

---

## 7. The second way: a `@Bean` method

```java
@Configuration
public class ClockConfig {
    @Bean
    public Clock clock() { return new Clock("UTC"); }
}
```

```
  ClockConfig.clock()         called
...
clock zone               = UTC
```

`Clock` has no `@Component` and Spring never calls its constructor. The bean definition for `clock`
has a **factory method** (`clock`) and a **factory bean** (`clockConfig`), so `createBeanInstance`
takes step 2: Spring gets the `ClockConfig` bean and calls `clock()` on it. You write the `new`.

Use this for classes you can't annotate (library types such as a `DataSource` or `ObjectMapper`), or
when building the object needs real code. `static @Bean` methods and how `@Configuration` proxies
these calls are separate topics, for a later module.

---

## 8. Nested class names as Strings

You rarely type a class name as a String, but the container does get them: a bean definition built
with `BeanDefinitionBuilder.genericBeanDefinition(String)`, a `String` converted to a `Class`
property, Boot's `@ConditionalOnClass(name = ...)`. `App` registers a bean by name and starts a fresh
context for each spelling:

```
dev.shermuhammad.ioc.beans.Outer$Mid          -> created Mid
dev.shermuhammad.ioc.beans.Outer.Mid          -> created Mid
dev.shermuhammad.ioc.beans.Outer$Mid$Deep     -> created Deep
dev.shermuhammad.ioc.beans.Outer$Mid.Deep     -> created Deep
dev.shermuhammad.ioc.beans.Outer.Mid.Deep     -> CannotLoadBeanClassException
```

The JVM's real (binary) name of a nested class uses `$`: `Outer$Mid$Deep`. That is what you see in
`getClass().getName()` and in the `.class` file names. `Class.forName` only accepts that form.

Spring resolves the String with `ClassUtils.forName`, which adds **one** fallback (7.1.0 source):

```txt
try Class.forName(name)
on ClassNotFoundException:
    if the part before the LAST dot starts with an upper-case letter:
        replace that last "." with "$" and try once more
    otherwise rethrow
```

So it only fixes the **last** dot:

- `Outer.Mid` → `Outer$Mid` ✅
- `Outer$Mid.Deep` → `Outer$Mid$Deep` ✅
- `Outer.Mid.Deep` → `Outer.Mid$Deep`, which doesn't exist ❌

The docs say you may use either `$` or `.` for a nested class. That is only fully true for one level
of nesting. **Always write `$`** and it works at any depth. The failure surfaces as
`CannotLoadBeanClassException` from `resolveBeanClass`, before any constructor logic runs.

---

## Summary

| Situation | What Spring calls |
|---|---|
| `registerBean(Class, Supplier)` | your supplier; no constructor choosing |
| `@Bean` method | that method, on the configuration bean |
| one constructor with parameters | that constructor, no annotation needed |
| several constructors, one `@Autowired` | the marked one |
| several constructors, none marked, a no-arg one exists | **the no-arg one** (dependencies not injected) |
| several constructors, none marked, no no-arg one | nothing: `No default constructor found` |
| private constructor | it, made accessible by reflection |
| nested class name as a String | `$` always works; `.` only for the last level |

## Pitfalls (beyond the docs)

- **Adding a no-arg constructor breaks injection silently.** See section 3. If a class needs a
  no-arg constructor for another framework, put `@Autowired` on the one Spring should use.
- **The error message points at the wrong fix.** "No default constructor found" tempts you to add a
  no-arg constructor, which turns a startup failure into a `NullPointerException` later.
- **A plain `DefaultListableBeanFactory` has no `AutowiredAnnotationBeanPostProcessor`.** Without it,
  step 4 returns `null` even for a single-constructor class, so `OneConstructor` fails with
  "No default constructor found". Contexts (and Boot) register the post-processor for you; a bare
  factory doesn't, unless you call `AnnotationConfigUtils.registerAnnotationConfigProcessors`.
- **Constructor choice is cached.** The resolved constructor is stored on the merged bean
  definition (step 3), so for prototypes the choice is made once, not per `getBean`.
- **Spring Boot changes nothing here.** Boot only registers your classes; the rules are the same.

## Things to try

1. **Remove the no-arg constructor.** Delete `NoArgWins()` and predict the output. Which row of the
   table in section 1 applies now? Run it and check `NoArgWins got repo?`.
2. **Two required `@Autowired`.** Put `@Autowired` on both constructors of `MarkedWins`. Predict the
   exception and its message, then confirm with a test using `assertThrowsExactly`.
3. **Optional constructors.** Mark both `NoChoice` constructors `@Autowired(required = false)`.
   Which one runs? Now remove `OneConstructor` from the context. Which one runs then, and why?
4. **Bare factory.** Create a `DefaultListableBeanFactory`, register `Repo` and `OneConstructor` with
   `registerBeanDefinition(name, new RootBeanDefinition(X.class))`, and call
   `getBean(OneConstructor.class)`. Predict the result, then add
   `factory.addBeanPostProcessor(new AutowiredAnnotationBeanPostProcessor())` (plus
   `setBeanFactory(factory)` on it) and try again.
5. **Deeper nesting.** Add `Outer.Mid.Deep.Deeper` and list every String spelling that
   `ClassUtils.forName` accepts. Check your list against the rule in section 8.

## References

- [Instantiating Beans (Bean Overview)](https://docs.spring.io/spring-framework/reference/core/beans/definition.html#beans-factory-class)
- [Constructor-based Dependency Injection](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html#beans-constructor-injection)
- [Using @Autowired](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html)
- [@Bean annotation](https://docs.spring.io/spring-framework/reference/core/beans/java/bean-annotation.html)
- [AutowiredAnnotationBeanPostProcessor Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/annotation/AutowiredAnnotationBeanPostProcessor.html)
- [AbstractAutowireCapableBeanFactory Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.html)
- [ClassUtils Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/util/ClassUtils.html)

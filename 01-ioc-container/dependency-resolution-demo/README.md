# Dependency Resolution: how the container fills in a bean's dependencies

The short version: **Spring first reads every recipe (`BeanDefinition`), and only then creates the
objects. While it creates a bean, it fills in each dependency, which is either a reference to
another bean or a plain value. Plain values start as Strings and are converted to the parameter's
type.** This module starts an `AnnotationConfigApplicationContext` by hand, makes every constructor
and post-processor print when it runs, and so shows that order and what each bean received.

It shows:

- that `refresh()` loads **all bean definitions before creating any bean**, which is why a
  **`BeanFactoryPostProcessor`** can still edit a recipe (here, a constructor argument);
- that a **`BeanPostProcessor`** gets the bean only *after* its constructor ran, so it can no longer
  change the constructor arguments;
- that a **reference** makes Spring create the other bean first, whatever the registration order;
- that **values** (`"100"`, `"true"`, `"3"`) are **converted** from String to `int` and `boolean`;
- that singletons are created during `refresh()`, but **`@Lazy` and prototype** beans on `getBean`;
- the traps: plain Spring injects an **unresolved `${placeholder}` literally**, `String` → `Duration`
  fails **even with `DefaultConversionService`**, and a **constructor cycle** fails at startup.

The reference docs explain this section with XML examples. This module uses annotation and
programmatic config only; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: registers the recipes, calls `refresh()`, then prints what each bean received and when lazy and prototype beans get created. |
| [OrderRepo](src/main/java/dev/shermuhammad/ioc/beans/OrderRepo.java) | A plain dependency. Other beans hold a reference to it. |
| [OrderService](src/main/java/dev/shermuhammad/ioc/beans/OrderService.java) | One reference (`OrderRepo`) and three `@Value` values: `int`, `boolean`, and an unresolvable `String` placeholder. |
| [Greeter](src/main/java/dev/shermuhammad/ioc/beans/Greeter.java) | Registered with constructor-argument values in its `BeanDefinition` (`"hello"`, `"3"`). |
| [Report](src/main/java/dev/shermuhammad/ioc/beans/Report.java) | A `@Lazy` singleton. |
| [Ticket](src/main/java/dev/shermuhammad/ioc/beans/Ticket.java) | A prototype bean that numbers its instances. |
| [RecipeEditor](src/main/java/dev/shermuhammad/ioc/bfpp/RecipeEditor.java) | `BeanFactoryPostProcessor`: shows no bean exists yet, and edits Greeter's first constructor argument. |
| [LateEditor](src/main/java/dev/shermuhammad/ioc/bpp/LateEditor.java) | `BeanPostProcessor`: gets the finished Greeter and can only call a setter on it. |
| [DependencyResolutionTest](src/test/java/dev/shermuhammad/ioc/DependencyResolutionTest.java) | Asserts the conversion rules and the three failure cases. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:dependency-resolution-demo:run
./gradlew :01-ioc-container:dependency-resolution-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0:

```
== 1. refresh(): recipes first, then objects ==
  BFPP: definitions loaded    = [orderService, orderRepo, greeter, report, ticket]
  BFPP: of those, objects     = []
  BFPP: greeter arg 0         = "hello" -> "hi"
  OrderRepo()                 created
  OrderService(OrderRepo,...) created
  Greeter("hi", 3)            created
  BPP:  greeter already built, greeting = "hi"; can only call setSuffix("!")
refresh() done

== 2. What each bean received ==
repo is the orderRepo bean? true
max    (from "${orders.max:100}") = 100
audit  (from "true")             = true
region (from "${orders.region}") = ${orders.region}
greeter times (from "3")         = 3
greeter.greet()                  = hi! hi! hi!

== 3. @Lazy and prototype: created on getBean ==
getBean(Report) ...
  Report(OrderRepo)           created
getBean(Ticket) twice ...
  Ticket()                    created #1
  Ticket()                    created #2
ticket numbers = 1, 2
```

The rest of this README explains every line.

---

## 1. What the docs say, in plain words

The docs' "Dependency Resolution Process" boils down to four statements:

1. The `ApplicationContext` is created with **configuration metadata** for all beans (here:
   `registerBean` and a `BeanDefinitionBuilder`; in real apps, `@Component` scanning and `@Bean`
   methods).
2. A bean's dependencies are expressed as **constructor arguments, properties, or factory-method
   arguments**, and they are provided **when the bean is actually created**.
3. Each dependency is either **a value** or **a reference to another bean**.
4. A value is **converted** from its given form (usually a String) to the type of the parameter.
   Spring can do this for all built-in types (`int`, `long`, `boolean`, ...) out of the box.

What the docs leave implicit is the **timing**, and that is the part this module makes visible:

```txt
refresh()
 ├─ obtain bean factory, load every BeanDefinition          ← recipes only, no objects
 ├─ invokeBeanFactoryPostProcessors                         ← BFPPs edit recipes        (section 2)
 ├─ registerBeanPostProcessors                              ← BPPs are created first
 ├─ ... (message source, events, listeners)
 └─ finishBeanFactoryInitialization
     ├─ add a default embedded value resolver if none        ← lenient ${...}            (section 5)
     └─ preInstantiateSingletons                            ← every non-lazy singleton  (sections 3–4)
          getBean → createBean → createBeanInstance (constructor + its arguments)
                              → populateBean (@Autowired fields / setters)
                              → initializeBean (BPP before → init methods → BPP after)
getBean later                                               ← @Lazy and prototype       (section 6)
```

### Value vs reference

| | Reference | Value |
|---|---|---|
| Annotation style | a parameter of a bean type (`OrderRepo repo`) | `@Value("...")` |
| In a `BeanDefinition` | `addConstructorArgReference("orderRepo")` | `addConstructorArgValue("3")` |
| Resolved by | `resolveDependency` → `getBean(...)` | placeholder + SpEL resolution, then `TypeConverter` |
| Result | the **same** singleton other beans get | a new converted value |
| Side effect | Spring records `registerDependentBean("orderRepo", "orderService")` | none |

---

## 2. Recipes first: what a `BeanFactoryPostProcessor` sees

```java
// App: only recipes are registered here
ctx.registerBean("orderService", OrderService.class);
ctx.registerBean("orderRepo", OrderRepo.class);
...
ctx.registerBeanDefinition("greeter", BeanDefinitionBuilder
        .genericBeanDefinition(Greeter.class)
        .addConstructorArgValue("hello")
        .addConstructorArgValue("3")
        .getBeanDefinition());
ctx.registerBean(RecipeEditor.class);
ctx.registerBean(LateEditor.class);
ctx.refresh();
```

```
  BFPP: definitions loaded    = [orderService, orderRepo, greeter, report, ticket]
  BFPP: of those, objects     = []
  BFPP: greeter arg 0         = "hello" -> "hi"
```

[RecipeEditor](src/main/java/dev/shermuhammad/ioc/bfpp/RecipeEditor.java) checks two things for
each of our bean names: `containsBeanDefinition` (is there a recipe?) and `containsSingleton` (is
there an object?). All five recipes exist and **no object does**. This is statement 1 of the docs:
metadata first, objects later.

Because nothing has been created, the BFPP can still change the recipe. It replaces Greeter's
indexed constructor argument 0:

```java
var args = bf.getBeanDefinition("greeter").getConstructorArgumentValues();
args.addIndexedArgumentValue(0, "hi");
```

A few lines later, `Greeter("hi", 3) created` shows that the constructor really received the
edited value. The `"hello"` the code registered never reached an object.

This is also how real infrastructure works: `PropertySourcesPlaceholderConfigurer` is a BFPP, and
`ConfigurationClassPostProcessor` (the one that reads `@Configuration`, `@ComponentScan` and `@Bean`)
is a `BeanDefinitionRegistryPostProcessor`. Both act on recipes before beans exist.

---

## 3. A reference creates the other bean first

```
  OrderRepo()                 created
  OrderService(OrderRepo,...) created
```

`orderService` was registered **before** `orderRepo`, so `preInstantiateSingletons` starts with it.
Yet `OrderRepo()` prints first. The order of events inside the container:

1. `getBean("orderService")` → `createBeanInstance`. `OrderService` has one constructor, so
   `AutowiredAnnotationBeanPostProcessor` returns it as the only candidate, and `ConstructorResolver`
   must build an argument for each parameter.
2. Parameter 0 is `OrderRepo`. `resolveDependency` finds the candidate `orderRepo` by type and calls
   `getBean("orderRepo")`.
3. `orderRepo` doesn't exist yet, so it is **created now**, recursively, and its constructor prints.
4. Back in step 1, the other parameters are resolved (section 4), then the `OrderService`
   constructor runs and prints.
5. Later, `preInstantiateSingletons` reaches `orderRepo` in its own loop, finds it in the singleton
   cache, and does nothing.

That recursion is how Spring orders bean creation for you. It also records that `orderService`
depends on `orderRepo`, so on `close()` it destroys `orderService` **first**.

```
repo is the orderRepo bean? true
```

The reference is the same singleton instance that `getBean(OrderRepo.class)` returns. A value never
is shared that way.

---

## 4. Values are converted from String

```java
public OrderService(OrderRepo repo,
                    @Value("${orders.max:100}") int max,
                    @Value("true") boolean audit,
                    @Value("${orders.region}") String region) { ... }
```

```
max    (from "${orders.max:100}") = 100
audit  (from "true")             = true
greeter times (from "3")         = 3
```

There are two paths to a value here, and both end in the same **`TypeConverter`**.

**`@Value` parameters.** In `DefaultListableBeanFactory.doResolveDependency`, the autowire candidate
resolver first asks "does this parameter carry `@Value`?" (`getSuggestedValue`). If it does, the
String goes through:

1. `resolveEmbeddedValue`: replaces `${...}` placeholders. `${orders.max:100}` has no property
   `orders.max`, so the default after the colon is used: `"100"`.
2. `evaluateBeanDefinitionString`: evaluates SpEL `#{...}` expressions, if any.
3. `TypeConverter.convertIfNecessary("100", int.class)` → `100`.

**Constructor-argument values in a `BeanDefinition`.** Greeter's recipe holds the String `"3"`, but
the constructor wants `int`. `ConstructorResolver` resolves the stored value and converts it with
the same `TypeConverter` (a `BeanWrapper`) before calling the constructor.

### Which converter?

`TypeConverter` tries, in order:

1. a **custom `PropertyEditor`** registered for the target type, if any;
2. the bean factory's **`ConversionService`**, if one is set;
3. Spring's **default `PropertyEditor`s** (primitives and their wrappers, `Class`, `Resource`,
   `Locale`, `Charset`, arrays and collections from comma-separated Strings, ...);
4. a few fallbacks (for example a public constructor that takes a `String`, or an enum constant name).

A plain `AnnotationConfigApplicationContext` has **no `ConversionService`**, so step 3 does all the
work in this demo. That is the "all built-in types" in the docs.

---

## 5. The trap: an unresolved placeholder is injected literally

```
region (from "${orders.region}") = ${orders.region}
```

No property `orders.region` exists and there is no default, yet startup succeeds and the bean gets
the String `"${orders.region}"`.

Why: this context has no `PropertySourcesPlaceholderConfigurer`. In that case
`finishBeanFactoryInitialization` registers a fallback embedded value resolver,
`strVal -> getEnvironment().resolvePlaceholders(strVal)`. `resolvePlaceholders` is **lenient**: it
leaves placeholders it can't resolve unchanged. The default in `${orders.max:100}` still works,
which is why that line looked fine.

The tests show the other two outcomes:

| Situation | Result | Test |
|---|---|---|
| no PSPC, `String` parameter | literal `"${orders.region}"` | `plainSpringInjectsAnUnresolvedPlaceholderLiterally` |
| no PSPC, `int` parameter | `UnsatisfiedDependencyException` caused by `TypeMismatchException`: `For input string: "${orders.region}"` | `unresolvedPlaceholderIntoIntFailsAtConversion` |
| PSPC registered | `BeanCreationException`, root cause `IllegalArgumentException`: `Could not resolve placeholder 'orders.region' in value "${orders.region}"` | `withPlaceholderConfigurerAnUnresolvedPlaceholderFailsStartup` |

**Spring Boot** always registers a `PropertySourcesPlaceholderConfigurer`
(`PropertyPlaceholderAutoConfiguration`), so in a Boot app the third row applies: a missing property
without a default fails startup. The silent first row only happens in plain Spring.

### The second trap: `Duration` is not a "built-in type"

```java
public NeedsDuration(@Value("PT10S") Duration timeout) { ... }
```

| Bean factory setup | Result |
|---|---|
| nothing (plain context) | fails: `no matching editors or conversion strategy found` |
| `setConversionService(new DefaultConversionService())` | **also fails**, same message |
| `DefaultConversionService` + `addConverter(String.class, Duration.class, Duration::parse)` | works: `PT10S` → 10 seconds |

There is no default `PropertyEditor` for `java.time` types, and `DefaultConversionService` (7.1.0)
has no String → `Duration` converter either. Its generic `ObjectToObjectConverter` looks for a
static `valueOf`, `of` or `from` method, and `Duration` only has `parse`. Spring Boot sets
`ApplicationConversionService` on the bean factory, which adds `StringToDurationConverter` (and
accepts `"10s"` as well as `"PT10S"`). That is why `@Value("10s") Duration` works in Boot and not
here. See the three `duration...` tests.

---

## 6. A `BeanPostProcessor` comes too late for constructor arguments

```
  Greeter("hi", 3)            created
  BPP:  greeter already built, greeting = "hi"; can only call setSuffix("!")
...
greeter.greet()                  = hi! hi! hi!
```

[LateEditor](src/main/java/dev/shermuhammad/ioc/bpp/LateEditor.java) runs in `initializeBean`, after
`createBeanInstance` and `populateBean`. The object exists, and the constructor has already used its
arguments. The BPP can call methods on it (here `setSuffix("!")`), or return a different object
(that is how AOP proxies are made), but it can't redo the `new`.

So the two extension points split the work by time:

| | `BeanFactoryPostProcessor` | `BeanPostProcessor` |
|---|---|---|
| Runs | once, after definitions are loaded | once per bean, after it is constructed |
| Works on | `BeanDefinition`s (recipes) | bean instances (objects) |
| Can change constructor args? | yes (section 2) | no |
| Can wrap / replace the object? | no | yes |

One exception: **`SmartInstantiationAwareBeanPostProcessor`**, a special BPP, runs *before*
construction. Its `determineCandidateConstructors` is how `AutowiredAnnotationBeanPostProcessor`
picks the constructor (see [bean-instantiation-demo](../bean-instantiation-demo/README.md)). It can
choose which constructor is used, but it still doesn't choose the argument values.

---

## 7. Singletons at `refresh()`, `@Lazy` and prototypes on `getBean`

```
refresh() done
...
getBean(Report) ...
  Report(OrderRepo)           created
getBean(Ticket) twice ...
  Ticket()                    created #1
  Ticket()                    created #2
ticket numbers = 1, 2
```

`preInstantiateSingletons` only creates beans that are **singleton and not lazy**. So during
`refresh()`, neither `Report` nor `Ticket` printed anything.

- `Report` is `@Lazy`. It is created on the first `getBean`, and its reference to `orderRepo`
  resolves to the existing singleton (no second `OrderRepo()` line). Later `getBean` calls return
  the same instance.
- `Ticket` is a prototype. Every `getBean` runs the whole create path again, so its dependencies are
  resolved again each time too.

This is what the docs mean by "dependencies are provided when the bean is actually created". It also
means a configuration error in a lazy or prototype bean (a bad placeholder, a missing dependency) is
only found **when it is first requested**, not at startup.

---

## 8. A constructor cycle fails

```java
public static class A { public A(B b) { } }
public static class B { public B(A a) { } }
```

```
Error creating bean with name 'dependencyResolutionTest.A': Requested bean is currently in creation:
Is there an unresolvable circular reference or an asynchronous initialization dependency?
```

From section 3: creating `A` needs `B`, creating `B` needs `A`, and `A` is still in the
"currently in creation" set because its constructor hasn't returned. There's no object to hand
over yet, so Spring throws `BeanCurrentlyInCreationException` (wrapped in
`UnsatisfiedDependencyException`). Test: `constructorCycleFails`.

With setter or field injection, plain Spring can break such a cycle by exposing an early reference
to a constructed but not yet initialized bean. Spring Boot 2.6+ turns that off by default
(`spring.main.allow-circular-references=false`), so in Boot every cycle fails.

---

## Summary

| Situation | Behaviour |
|---|---|
| BFPP runs | all definitions exist, no application bean exists yet |
| BFPP edits a constructor argument | the constructor receives the edited value |
| BPP runs | the bean is already constructed; only methods or a replacement object |
| reference parameter | `getBean` on the other bean, created now if needed; same instance |
| `@Value("true")` / `"3"` into `boolean` / `int` | converted by the default `PropertyEditor`s |
| `${x:default}` with no `x` | default used, even without PSPC |
| `${x}` with no `x`, plain Spring | literal `"${x}"` injected (or a `TypeMismatchException` for non-String) |
| `${x}` with no `x`, PSPC / Boot | startup fails: `Could not resolve placeholder 'x'` |
| String → `Duration` | fails in plain Spring and with `DefaultConversionService`; works in Boot |
| `@Lazy` / prototype | created, and dependencies resolved, on `getBean` |
| constructor cycle | `BeanCurrentlyInCreationException` |

## Pitfalls (beyond the docs)

- **Silent literal placeholders.** A plain-Spring app without `PropertySourcesPlaceholderConfigurer`
  starts happily with `"${db.url}"` as a URL. Boot doesn't have this problem; in plain Spring,
  register a PSPC as a `static @Bean` so it runs early enough.
- **Late failures in lazy beans.** `@Lazy` (or `spring.main.lazy-initialization=true` in Boot) moves
  resolution errors from startup to the first request. Fast startup, but a broken bean is found in
  production.
- **"It worked in Boot."** `"10s"` → `Duration`, `"5MB"` → `DataSize`, and comma lists into
  `List<Duration>` rely on Boot's `ApplicationConversionService`. Moving the code to a plain Spring
  context or a minimal test context breaks it.
- **`getBean` inside a BFPP.** It would create a bean before the other BFPPs have edited its recipe,
  and before BPPs exist (so no `@Autowired`, no proxies). Spring logs "is not eligible for getting
  processed by all BeanPostProcessors". Read definitions in a BFPP, never beans.
- **Prototype dependencies inside a singleton.** A prototype injected into a singleton is resolved
  once, when the singleton is created. You get one instance forever, not a new one per use. Use
  `ObjectProvider<Ticket>` or `@Lookup` for "new one each time".

## Things to try

1. **Give `orders.region` a value.** Before `refresh()`, add
   `ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("demo", Map.of("orders.region", "EU")))`.
   Predict the `region` line, then run.
2. **Break the conversion.** Change Greeter's second argument from `"3"` to `"three"`. Predict which
   exception you get and at which moment (during `refresh()`, or at `getBean`?). Then mark Greeter
   lazy (`.setLazyInit(true)` on the builder) and compare.
3. **BFPP vs BPP.** In `LateEditor`, try to change Greeter's greeting to `"hey"`. You can't without
   adding a setter. Now do it in `RecipeEditor` instead, and explain why one place works.
4. **Destroy order.** Give `OrderRepo` and `OrderService` a `@PreDestroy` method that prints (add
   `jakarta.annotation-api` to this module, or implement `DisposableBean`). Predict the order on
   `close()`, then check it against section 3.
5. **Make `Duration` work.** Set a `DefaultConversionService` with a `String` → `Duration`
   converter on `ctx.getBeanFactory()` and add a `@Value("PT2S") Duration timeout` to
   `OrderService`. Then try `"2s"` and explain the failure.

## References

- [Dependencies: Dependency Resolution Process](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html#beans-dependency-resolution)
- [Container Extension Points](https://docs.spring.io/spring-framework/reference/core/beans/factory-extension.html)
- [Using `@Value`](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/value-annotations.html)
- [Spring Type Conversion](https://docs.spring.io/spring-framework/reference/core/validation/convert.html)
- [`AutowireCapableBeanFactory#resolveDependency` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/AutowireCapableBeanFactory.html)
- [`TypeConverter` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/TypeConverter.html)
- [`PropertySourcesPlaceholderConfigurer` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/support/PropertySourcesPlaceholderConfigurer.html)
- [`BeanCurrentlyInCreationException` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/BeanCurrentlyInCreationException.html)

# @DependsOn: ordering beans that never inject each other

Normally Spring works out creation order from injection: if `Car` takes an `Engine` in its
constructor, `Engine` must exist first, so the container builds it first. **`@DependsOn` is for
the case where that signal is missing.** Two beans meet only through shared state (a database
schema, a static registry, a JDBC driver, a system property), so the container can't see that one
needs the other. This module builds exactly that situation, shows the wrong order Spring picks on
its own, and then fixes it with `@DependsOn` on a class, on a `@Bean` method and directly on the
bean definition.

It shows:

- that **without any link**, singletons are created in **registration order**, so a bean can read
  shared state before the bean that sets it up exists;
- that **`@DependsOn("schemaMigrator")`** forces the named bean to be created first, and that the
  annotation ends up as the **`dependsOn` property of the bean definition** plus a recorded
  **dependent-bean** link;
- that several names are initialized **in the order they are listed**;
- that **destruction runs the other way**: dependents are destroyed before the beans they depend
  on, and destroying one bean **takes its dependents down with it**;
- the trap: a **bare `DefaultListableBeanFactory` ignores the annotation**, because it's the
  annotation *reader*, not the container, that turns `@DependsOn` into definition metadata;
- that a **cycle** or a **misspelled name** fails the startup with a `BeanCreationException`;
- (tests) that **`@Order` does not change creation order**, and that depending on a **`@Lazy`**
  bean from an eager bean creates it at startup anyway.

The reference docs explain this section with XML (`depends-on="..."`). This module uses
annotation and programmatic config only; nothing here needs XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests. No extra dependencies.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: one small context or factory per scenario; prints when each bean is created and destroyed, or why the startup failed. |
| [Log](src/main/java/dev/shermuhammad/ioc/Log.java) | Prints an event and remembers it, so the tests can assert the order. |
| [Database](src/main/java/dev/shermuhammad/ioc/beans/db/Database.java) | Static, shared state. Not a bean. This is the only thing the beans below have in common. |
| [SchemaMigrator](src/main/java/dev/shermuhammad/ioc/beans/db/SchemaMigrator.java) | Creates the `orders` table as a side effect of being constructed. Nobody injects it. |
| [SeedData](src/main/java/dev/shermuhammad/ioc/beans/db/SeedData.java) | Inserts 3 rows; throws if the table doesn't exist yet. |
| [ReportService](src/main/java/dev/shermuhammad/ioc/beans/report/ReportService.java) | Reads the tables and row count in its constructor, and prints what it saw. No annotations. |
| [MigratedReportService](src/main/java/dev/shermuhammad/ioc/beans/report/MigratedReportService.java) | `ReportService` plus `@DependsOn("schemaMigrator")` at class level. |
| [ReportConfig](src/main/java/dev/shermuhammad/ioc/config/ReportConfig.java) | `@Bean` methods; `reportService()` is declared first and carries `@DependsOn({"schemaMigrator", "seedData"})`. |
| [Chicken](src/main/java/dev/shermuhammad/ioc/beans/cycle/Chicken.java), [Egg](src/main/java/dev/shermuhammad/ioc/beans/cycle/Egg.java) | Each `@DependsOn` the other: a cycle. |
| [EarlyBird](src/main/java/dev/shermuhammad/ioc/beans/order/EarlyBird.java), [Worm](src/main/java/dev/shermuhammad/ioc/beans/order/Worm.java) | `EarlyBird` has `@Order(HIGHEST_PRECEDENCE)`; used by a test to show `@Order` isn't an initialization order. |
| [DependsOnTest](src/test/java/dev/shermuhammad/ioc/DependsOnTest.java) | 13 tests: every scenario of `main`, plus the `@Order` and `@Lazy` cases. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:depends-on-demo:run
./gradlew :01-ioc-container:depends-on-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 (standard output only;
Spring's own `WARNING: Exception encountered during context initialization` lines for the two
failure scenarios at the end go to standard error):

```
== 1. No depends-on: creation follows registration order ==
  ReportService() created, sees tables=[], rows=0
  SchemaMigrator() created, table 'orders' created
-- close():
  SchemaMigrator destroyed
  ReportService destroyed

== 2. @DependsOn on the class ==
  SchemaMigrator() created, table 'orders' created
  MigratedReportService() created, sees tables=[orders], rows=0
definition dependsOn(reportService)  = [schemaMigrator]
getDependentBeans(schemaMigrator)    = [reportService]
getDependenciesForBean(reportService) = [schemaMigrator]
-- close():
  MigratedReportService destroyed
  SchemaMigrator destroyed

== 3. @DependsOn on a @Bean method, two names ==
  SchemaMigrator() created, table 'orders' created
  SeedData() created, inserted 3 rows
  ReportService() created, sees tables=[orders], rows=3
getDependenciesForBean(reportService) = [schemaMigrator, seedData, reportConfig]
-- close(): dependents go first
  ReportService destroyed
  SeedData destroyed
  SchemaMigrator destroyed

== 4. Destroying one bean destroys its dependents first ==
  SchemaMigrator() created, table 'orders' created
  SeedData() created, inserted 3 rows
  ReportService() created, sees tables=[orders], rows=3
-- destroySingleton("schemaMigrator"):
  ReportService destroyed
  SchemaMigrator destroyed
containsSingleton(reportService) = false
containsSingleton(seedData)      = true
-- close():
  SeedData destroyed

== 5. Trap: a bare bean factory ignores @DependsOn ==
definition dependsOn(reportService) = null
  MigratedReportService() created, sees tables=[], rows=0
  SchemaMigrator() created, table 'orders' created
-- same factory setup, but setDependsOn(..) on the definition:
  SchemaMigrator() created, table 'orders' created
  ReportService() created, sees tables=[orders], rows=0

== 6. Circular @DependsOn fails at startup ==
refresh() FAILED: BeanCreationException
  message: Error creating bean with name 'egg': Circular depends-on relationship between 'egg' and 'chicken'

== 7. @DependsOn naming a bean that does not exist ==
refresh() FAILED: BeanCreationException
  message: Error creating bean with name 'reportService': 'reportService' depends on missing bean 'schemaMigrater'
```

The rest of this README explains every line.

---

## 1. What `@DependsOn` is for

The container decides creation order from the **dependency graph**. Every time it resolves a
constructor argument, an `@Autowired` field or a `@Bean` method parameter, it calls `getBean(..)`
for that collaborator, so the collaborator is created (and fully initialized) first. You get the
right order for free, as long as the dependency is **visible in a signature**.

Some dependencies aren't. `ReportService` reads a table that `SchemaMigrator` creates, but it has
no field, parameter or method that mentions `SchemaMigrator`. As far as the container knows, the
two are unrelated, so it falls back to the order the definitions were registered in.

`@DependsOn` declares that hidden edge. It means: **"before you create me, create these beans
first, by name, and when shutting down, destroy me before them."** Nothing gets injected.

```
@DependsOn         (org.springframework.context.annotation)  -> read by the annotation reader
   │                 (AnnotationConfigUtils.processCommonDefinitionAnnotations)
   ▼
BeanDefinition.setDependsOn(String...)   (org.springframework.beans.factory.config)
   │
   ▼
AbstractBeanFactory.doGetBean(..)        -> getBean(dep) for each name, before creating this bean
DefaultSingletonBeanRegistry             -> registerDependentBean(dep, bean): used for destruction
```

| | Injection (`Car(Engine e)`) | `@DependsOn("engine")` |
|---|---|---|
| Creates the other bean first | yes | yes |
| Hands you a reference | yes | no |
| Found by | type (then qualifier/name) | **bean name only** |
| Destroys you first on shutdown | yes | yes |
| Visible in your code | yes | only as a string |

So the rule of thumb: **if you can inject it, inject it.** `@DependsOn` is for side-effect
dependencies only.

## 2. Without it: registration order wins

```java
ctx.registerBean("reportService", ReportService.class);
ctx.registerBean("schemaMigrator", SchemaMigrator.class);
ctx.refresh();
```

```
  ReportService() created, sees tables=[], rows=0
  SchemaMigrator() created, table 'orders' created
```

At the end of `refresh()`, `preInstantiateSingletons()` walks the bean names **in registration
order** and calls `getBean(name)` on each eager singleton. `reportService` comes first and has no
declared dependencies, so it is built immediately and sees an empty database. Nothing fails here,
which is the point: in a real app the report would silently return nothing, or blow up much later
on first query. On `close()` the singletons are destroyed in **reverse creation order**, so
`SchemaMigrator` goes first.

(Registration order is what you get with `registerBean` here. With component scanning it's the
order of classes found on the classpath, which is even less something you should rely on.)

## 3. `@DependsOn` on the class

[MigratedReportService](src/main/java/dev/shermuhammad/ioc/beans/report/MigratedReportService.java)
is the same class plus one annotation, and it is **still registered first**:

```java
@DependsOn("schemaMigrator")
public class MigratedReportService extends ReportService {}
```

```
  SchemaMigrator() created, table 'orders' created
  MigratedReportService() created, sees tables=[orders], rows=0
definition dependsOn(reportService)  = [schemaMigrator]
getDependentBeans(schemaMigrator)    = [reportService]
getDependenciesForBean(reportService) = [schemaMigrator]
```

What happened, in order:

1. `registerBean(..)` goes through the `AnnotatedBeanDefinitionReader`, which calls
   `AnnotationConfigUtils.processCommonDefinitionAnnotations(..)`. That method reads `@Lazy`,
   `@Primary`, `@Fallback` (6.2+), `@DependsOn`, `@Role`, `@Description` and `@Proxyable` (7.0+) and
   copies them onto the definition. After this step the annotation is irrelevant: the container
   only looks at `BeanDefinition.getDependsOn()` (line 1 of the metadata output).
2. `preInstantiateSingletons()` reaches `reportService` first and calls `getBean("reportService")`.
3. `doGetBean` merges the definition and, **before creating the instance**, loops over
   `getDependsOn()`. For each name it:
   - checks `isDependent(beanName, dep)` to detect a cycle (section 7);
   - calls `registerDependentBean(dep, beanName)`, which records "`reportService` depends on
     `schemaMigrator`" in two maps (lines 2 and 3 of the metadata output read them back);
   - calls `getBean(dep)`, which creates `schemaMigrator` through its **full lifecycle**.
4. Only then does it create `reportService`, which now sees the table.

On `close()` the order flips: `MigratedReportService destroyed`, then `SchemaMigrator destroyed`.

## 4. `@DependsOn` on a `@Bean` method, with two names

```java
@Bean
@DependsOn({"schemaMigrator", "seedData"})
public ReportService reportService() { return new ReportService(); }

@Bean public SeedData seedData() { ... }
@Bean public SchemaMigrator schemaMigrator() { ... }
```

```
  SchemaMigrator() created, table 'orders' created
  SeedData() created, inserted 3 rows
  ReportService() created, sees tables=[orders], rows=3
getDependenciesForBean(reportService) = [schemaMigrator, seedData, reportConfig]
```

On a `@Bean` method the annotation is read by `ConfigurationClassBeanDefinitionReader` and lands
on the same `dependsOn` property. `reportService` is declared first but created last.

The surprise is the third name, **`reportConfig`**. Nobody wrote that. A `@Bean` method is an
instance method on the configuration bean, so to call it the container needs the `reportConfig`
instance. `ConstructorResolver.instantiateUsingFactoryMethod(..)` gets it with
`getBean("reportConfig")` and records `registerDependentBean("reportConfig", "reportService")`.
The registry doesn't distinguish "declared with `@DependsOn`" from "needed to build me"; both are
just dependency edges, and both count for destruction order. (A `static` `@Bean` method has no
factory instance, so that edge wouldn't appear.) The names
are processed by a plain `for` loop **in array order**, so `schemaMigrator` is created before
`seedData`, which is why `SeedData` finds its table.

Be careful with that last point. The ordering inside the array is an implementation detail; the
docs only promise that all listed beans are initialized first. `SeedData` really depends on
`SchemaMigrator`, so the honest fix would be `@DependsOn("schemaMigrator")` on `seedData()` itself.

## 5. Destruction: dependents go first

```
-- close(): dependents go first
  ReportService destroyed
  SeedData destroyed
  SchemaMigrator destroyed
```

This is the half of `@DependsOn` that the docs mention in one sentence and people forget: the
relationship **also controls shutdown**. `DefaultSingletonBeanRegistry.destroySingletons()` walks
the disposable beans in reverse registration order, and `destroyBean(name, ..)` first looks up
`dependentBeanMap` for that name and **destroys every dependent before the bean itself**.

Section 4 of `main` shows that directly by destroying just one bean (in a fresh context built from
the same config):

```java
ctx.getDefaultListableBeanFactory().destroySingleton("schemaMigrator");
```

```
-- destroySingleton("schemaMigrator"):
  ReportService destroyed
  SchemaMigrator destroyed
containsSingleton(reportService) = false
containsSingleton(seedData)      = true
```

You asked for `schemaMigrator` only, and `reportService` went with it, because a bean that
depends on a destroyed bean can't be trusted to keep working. `seedData` is untouched: it doesn't
depend on `schemaMigrator` (nothing declared that), so it is the only one left for `close()`:

```
-- close():
  SeedData destroyed
``` The same cascade applies to dependencies
recorded by injection, not just by `@DependsOn`: `registerDependentBean` is called for both.

## 6. Trap: a bare bean factory ignores the annotation

```java
var bf = new DefaultListableBeanFactory();
bf.registerBeanDefinition("reportService", new RootBeanDefinition(MigratedReportService.class));
bf.registerBeanDefinition("schemaMigrator", new RootBeanDefinition(SchemaMigrator.class));
bf.preInstantiateSingletons();
```

```
definition dependsOn(reportService) = null
  MigratedReportService() created, sees tables=[], rows=0
  SchemaMigrator() created, table 'orders' created
```

Same class, same annotation, wrong order. A `RootBeanDefinition` built from a class is just a
class name plus properties; nobody parsed the class's annotations, so `dependsOn` is `null`. The
container never reads `@DependsOn` itself. This matters whenever definitions are built by hand:
`BeanDefinitionRegistryPostProcessor`s, `ImportBeanDefinitionRegistrar`s, framework code. The
Javadoc says the same thing from the other side: `@DependsOn` at class level only has an effect
when the class is registered through component scanning or the annotation reader.

The fix is to set the property the annotation would have set:

```java
var def = new RootBeanDefinition(ReportService.class);
def.setDependsOn("schemaMigrator");
```

```
-- same factory setup, but setDependsOn(..) on the definition:
  SchemaMigrator() created, table 'orders' created
  ReportService() created, sees tables=[orders], rows=0
```

## 7. A `@DependsOn` cycle fails the startup

```java
@DependsOn("egg")     public class Chicken {}
@DependsOn("chicken") public class Egg {}
```

```
refresh() FAILED: BeanCreationException
  message: Error creating bean with name 'egg': Circular depends-on relationship between 'egg' and 'chicken'
```

`getBean("chicken")` records "chicken depends on egg" and calls `getBean("egg")`. For `egg`'s
own `dependsOn`, `isDependent("egg", "chicken")` checks the map that was just written, finds that
`chicken` already depends on `egg`, and throws. The error names `egg`, not `chicken`, because
it's raised while processing the second bean.

Unlike constructor-injection cycles, there is **no way out** of this one: no early reference, no
`@Lazy` proxy (compare the [circular-dependency-demo](../circular-dependency-demo)). An ordering
cycle is a contradiction, so it always fails.

## 8. A name that doesn't exist

```java
ctx.registerBean("reportService", ReportService.class, bd -> bd.setDependsOn("schemaMigrater"));
```

```
refresh() FAILED: BeanCreationException
  message: Error creating bean with name 'reportService': 'reportService' depends on missing bean 'schemaMigrater'
```

`getBean("schemaMigrater")` throws `NoSuchBeanDefinitionException`, which `doGetBean` wraps in a
`BeanCreationException` whose cause is the original exception (the test checks the cause). The
good news is that it fails at startup for an eager bean. The bad news is that the name is a plain
string, so renaming a `@Bean` method or a class (which changes the default bean name) breaks it
with no compiler help. For a lazy bean it fails only on first use.

---

## Summary

| Situation | Behaviour |
|---|---|
| No injection, no `@DependsOn` | Created in registration order; shared state may not be ready. |
| `@DependsOn("x")` on a scanned/registered class or a `@Bean` method | `x` is fully created first; recorded via `registerDependentBean`. |
| Several names | All created first, in array order (don't rely on that order between them). |
| `close()` | Dependents destroyed before what they depend on. |
| `destroySingleton("x")` | Also destroys every bean that depends on `x`, first. |
| `new RootBeanDefinition(AnnotatedClass.class)` | Annotation ignored; use `setDependsOn(..)`. |
| Cycle | `BeanCreationException`: `Circular depends-on relationship between ..`. |
| Unknown name | `BeanCreationException` caused by `NoSuchBeanDefinitionException`. |
| `@Order` on a bean | Sorts injected lists only; creation order unchanged (test). |
| Eager bean `@DependsOn` a `@Lazy` bean | The lazy bean is created at startup (test). |

## Pitfalls (beyond the docs)

- **It's a string.** Bean names come from method names (`@Bean`) or decapitalized class names
  (`@Component`). Rename either and `@DependsOn` breaks at runtime. Prefer injection whenever the
  dependency can be expressed as one. If you need an ordering but not a reference, injecting an
  `ObjectProvider<SchemaMigrator>` and *not* using it doesn't create anything, so it doesn't help;
  injecting the bean itself does.
- **`@Order` and `Ordered` are not initialization order.** They sort beans in injected
  `List`s/arrays and order some callbacks (post-processors, listeners). They have no effect on when
  a singleton is created (`orderDoesNotChangeCreationOrder` in the test).
- **It defeats `@Lazy` on the dependency.** If an eager bean `@DependsOn` a lazy bean, the lazy
  bean is created during `refresh()`, exactly like injecting it would
  (`anEagerBeanThatDependsOnALazyBeanCreatesItAtStartup`). If both are lazy, nothing is created
  until first use, and then still in the right order. See the
  [eager-vs-lazy-initialization-demo](../eager-vs-lazy-initialization-demo).
- **A failing dependency fails you.** If `schemaMigrator` throws in its constructor, every bean
  that depends on it fails too, even though it never uses the instance. With `getBean(Type.class)`
  Spring 6.x/7.x wraps it as `Failed to initialize dependency 'schemaMigrator' of ReportService
  bean 'reportService': ..`. Read the root cause.
- **Spring Boot does this for you in common cases.** Boot's database initialization
  (`DatabaseInitializationDependencyConfigurer`, Flyway, Liquibase, `spring.sql.init`) adds
  `dependsOn` to the bean definitions of `EntityManagerFactory`, `JdbcTemplate` and friends with a
  `BeanFactoryPostProcessor`, so they wait for migrations. Mark your own bean with
  `@DependsOnDatabaseInitialization` instead of naming Flyway's bean. That is the same mechanism
  as section 6: a post-processor setting the definition property.
- **Often there's a better hook.** If you need "after all singletons exist", use
  `SmartInitializingSingleton` or an `ApplicationReadyEvent`/`ContextRefreshedEvent` listener;
  if you need startup/shutdown phases, use `SmartLifecycle` with `getPhase()`. `@DependsOn` is for
  "this specific bean before that specific bean".

## Things to try

1. **Fix the honest way.** Remove `"seedData"`'s reliance on array order: swap the array in
   [ReportConfig](src/main/java/dev/shermuhammad/ioc/config/ReportConfig.java) to
   `{"seedData", "schemaMigrator"}`. Predict the failure, run, then fix it by putting
   `@DependsOn("schemaMigrator")` on `seedData()`. Does `getDependentBeans("schemaMigrator")` now
   list one bean or two?
2. **Injection records the same edge.** Give `SeedData` a constructor parameter
   `SchemaMigrator migrator` (and pass it from the `@Bean` method). Without any `@DependsOn` on
   `seedData()`, print `getDependentBeans("schemaMigrator")` and call
   `destroySingleton("schemaMigrator")`. Predict which beans get destroyed.
3. **Prototype dependent.** Register `MigratedReportService` with `bd.setScope("prototype")` and
   call `getBean` twice. How many times is `SchemaMigrator` created, and is
   `ReportService destroyed` printed on `close()`? Why not?
4. **Do it in a post-processor.** Write a `BeanFactoryPostProcessor` that adds `"schemaMigrator"`
   to the `dependsOn` of every bean whose class name ends with `Service` (keeping any existing
   names). Register the plain `ReportService` and check the order changes. This is what Boot's
   database-initialization support does.
5. **Alias as a name.** Register `schemaMigrator` with an alias `migrator` and use
   `@DependsOn("migrator")`. Predict what `getDependentBeans("schemaMigrator")` returns.

## References

- [Using `depends-on`](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-dependson.html)
  (reference docs, XML examples)
- [`@DependsOn` in Java-based configuration](https://docs.spring.io/spring-framework/reference/core/beans/java/bean-annotation.html)
- [`@DependsOn` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/DependsOn.html)
- [`BeanDefinition#setDependsOn` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanDefinition.html#setDependsOn(java.lang.String...))
- [`ConfigurableBeanFactory#getDependentBeans` / `getDependenciesForBean` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/ConfigurableBeanFactory.html)
- [`DefaultSingletonBeanRegistry#destroySingleton` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.html#destroySingleton(java.lang.String))
- [Spring Boot: Initialize a Database Before Hibernate / `@DependsOnDatabaseInitialization`](https://docs.spring.io/spring-boot/how-to/data-initialization.html)

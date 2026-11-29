# Lookup method injection: giving a singleton a fresh prototype on every call

A singleton gets its dependencies **once**, when it is created. If one of those dependencies is a
prototype, the singleton keeps that single instance for the rest of its life, and "prototype"
stops meaning anything. The fix is always the same idea: **ask the container again each time**.
This module puts the ways of doing that side by side on one tiny stateful `Command`: calling
`getBean` yourself, **`@Lookup`** (Spring generates a CGLIB subclass that overrides a method for
you), and **`ObjectProvider` / `jakarta.inject.Provider`**. Every `Command` prints a number when
it's created, so the output shows exactly how many instances each approach makes.

It shows:

- the **stale prototype**: a prototype injected into a singleton's constructor is the same object
  on every call;
- **`ApplicationContextAware` + `getBean`**: correct, but the business class now depends on Spring;
- **`@Lookup` by return type**: the bean is a `LookupCommandManager$$SpringCGLIB$$0` subclass of an
  **abstract** class, the override is recorded on the **merged** bean definition only, and
  component scanning accepts an abstract class only because it has a `@Lookup` method;
- that the fresh object comes from the **target's scope**, not from `@Lookup`: a singleton target
  returns the same instance every time;
- **`@Lookup("urgentCommand")`** by name, and the trap: an **ambiguous by-type lookup** doesn't
  fail at startup, it fails **when the method is called**;
- that `@Lookup` is **silently ignored** on an instance returned from a **`@Bean` method**, even
  for the same class that works when scanned;
- beyond the docs: a lookup method **can take arguments**, and they're passed to the `@Bean`
  method; a **final** lookup method is silently left alone, a **final class** fails at startup;
- that `ObjectProvider` and `Provider` do the same job **without subclassing**, and work in `@Bean`
  methods;
- the pitfall: a **prototype scoped proxy** gives a **new target per method call**, so
  `setState(..)` and `execute()` land on two different objects.

The reference docs show lookup methods with XML (`<lookup-method name=".." bean=".."/>`). That's
exactly what `@Lookup` declares, so this module uses `@Lookup`, `@Component` and `@Bean` only.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain. JUnit 5 for the tests. One extra dependency in this module's
[build.gradle.kts](build.gradle.kts): `jakarta.inject:jakarta.inject-api:2.0.1`, only for the
`jakarta.inject.Provider` example (Spring supports the type but doesn't ship it).

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: one small context per scenario; calls `process(..)` a few times and prints which `Command` did the work. |
| [Command](src/main/java/dev/shermuhammad/ioc/beans/Command.java) | The stateful collaborator: `setState(..)` then `execute()`. Numbers its instances and prints `new Command#N(label)`. Its `close()` is the inferred destroy method of a `@Bean`. |
| [CommandManager](src/main/java/dev/shermuhammad/ioc/beans/CommandManager.java) | `String process(Object state)`: what every variant implements. |
| [FieldCommandManager](src/main/java/dev/shermuhammad/ioc/beans/stale/FieldCommandManager.java) | Gets a `Command` through its constructor. The stale-prototype problem (and, with a scoped proxy, the pitfall). |
| [AwareCommandManager](src/main/java/dev/shermuhammad/ioc/beans/aware/AwareCommandManager.java) | `ApplicationContextAware`, calls `getBean(Command.class)` on every `process`. |
| [LookupCommandManager](src/main/java/dev/shermuhammad/ioc/beans/lookup/LookupCommandManager.java) | Abstract `@Component` with `@Lookup protected abstract Command createCommand()`. |
| [AbstractWithoutLookup](src/main/java/dev/shermuhammad/ioc/beans/lookup/AbstractWithoutLookup.java) | Abstract `@Component` with no `@Lookup`: scanning skips it. |
| [NamedLookupCommandManager](src/main/java/dev/shermuhammad/ioc/beans/named/NamedLookupCommandManager.java) | `@Lookup("urgentCommand")`. |
| [TypeLookupCommandManager](src/main/java/dev/shermuhammad/ioc/beans/named/TypeLookupCommandManager.java) | Plain `@Lookup` next to two `Command` beans. |
| [ConcreteLookupCommandManager](src/main/java/dev/shermuhammad/ioc/beans/concrete/ConcreteLookupCommandManager.java) | A **concrete** class whose concrete `@Lookup` method throws if it isn't overridden. Used both scanned and from a `@Bean` method. |
| [ArgsCommandManager](src/main/java/dev/shermuhammad/ioc/beans/args/ArgsCommandManager.java) | `@Lookup protected abstract Command createCommand(String label)`. |
| [ProviderCommandManager](src/main/java/dev/shermuhammad/ioc/beans/provider/ProviderCommandManager.java), [JakartaProviderCommandManager](src/main/java/dev/shermuhammad/ioc/beans/provider/JakartaProviderCommandManager.java) | Plain classes taking `ObjectProvider<Command>` / `Provider<Command>`. No annotations. |
| [PrototypeCommandConfig](src/main/java/dev/shermuhammad/ioc/config/PrototypeCommandConfig.java) | `@Bean @Scope("prototype") Command command()`. |
| [SingletonCommandConfig](src/main/java/dev/shermuhammad/ioc/config/SingletonCommandConfig.java) | The same bean, left as a singleton. |
| [TwoCommandsConfig](src/main/java/dev/shermuhammad/ioc/config/TwoCommandsConfig.java) | Two prototypes, `routineCommand` and `urgentCommand`. |
| [ArgsCommandConfig](src/main/java/dev/shermuhammad/ioc/config/ArgsCommandConfig.java) | `@Bean @Scope("prototype") Command command(String label)`, with no `String` bean anywhere. |
| [BeanMethodConfig](src/main/java/dev/shermuhammad/ioc/config/BeanMethodConfig.java) | `@Bean ConcreteLookupCommandManager manager() { return new ConcreteLookupCommandManager(); }` |
| [ProviderConfig](src/main/java/dev/shermuhammad/ioc/config/ProviderConfig.java) | The two provider-based managers, from `@Bean` methods. |
| [ScopedProxyConfig](src/main/java/dev/shermuhammad/ioc/config/ScopedProxyConfig.java) | `@Scope(value = "prototype", proxyMode = TARGET_CLASS)` on the `Command` bean. |
| [LookupMethodInjectionTest](src/test/java/dev/shermuhammad/ioc/LookupMethodInjectionTest.java) | 19 tests: every scenario of `main`, plus registering the abstract class directly, prototypes never being destroyed, and the two `final` cases. |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:lookup-method-injection-demo:run
./gradlew :01-ioc-container:lookup-method-injection-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0:

```
== 1. The problem: a prototype injected into a singleton ==
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
process(B) -> Command#1(prototype) ran with state=B
process(C) -> Command#1(prototype) ran with state=C
close():
(no 'closed' line: the container never destroys prototypes)

== 2. ApplicationContextAware: ask the container on every call ==
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
process(B) -> Command#2(prototype) ran with state=B
  new Command#3(prototype)
process(C) -> Command#3(prototype) ran with state=C

== 3. @Lookup by return type ==
declared class abstract?      true
actual class                  = LookupCommandManager$$SpringCGLIB$$0
its superclass                = LookupCommandManager
ctx.getType(..)               = LookupCommandManager$$SpringCGLIB$$0
overrides on registered def   = []
overrides on merged def       = [LookupOverride for method 'createCommand']
abstract @Component without @Lookup scanned? false
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
process(B) -> Command#2(prototype) ran with state=B
  new Command#3(prototype)
process(C) -> Command#3(prototype) ran with state=C

== 4. @Lookup with a singleton target ==
  new Command#1(singleton)
process(A) -> Command#1(singleton) ran with state=A
process(B) -> Command#1(singleton) ran with state=B
process(C) -> Command#1(singleton) ran with state=C
close():
  Command#1(singleton) closed

== 5. Two Command beans: @Lookup("urgentCommand") vs plain @Lookup ==
context started; both managers exist
  new Command#1(urgent)
by name -> Command#1(urgent) ran with state=A
by type -> FAILED at call time: NoUniqueBeanDefinitionException
  message: No qualifying bean of type 'dev.shermuhammad.ioc.beans.Command' available: expected single matching bean but found 2: routineCommand,urgentCommand

== 6. The same class: scanned vs returned from a @Bean method ==
scanned:  class = ConcreteLookupCommandManager$$SpringCGLIB$$0
  new Command#1(prototype)
scanned:  process(A) -> Command#1(prototype) ran with state=A
@Bean:    class = ConcreteLookupCommandManager
@Bean:    process(A) -> UnsupportedOperationException: createCommand() was not overridden by Spring

== 7. Beyond the docs: a lookup method with arguments ==
  new Command#1(first)
process("first", A)  -> Command#1(first) ran with state=A
  new Command#2(second)
process("second", B) -> Command#2(second) ran with state=B

== 8. ObjectProvider and jakarta.inject.Provider, from @Bean methods ==
ObjectProvider: class = ProviderCommandManager
  new Command#1(prototype)
ObjectProvider: process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
ObjectProvider: process(B) -> Command#2(prototype) ran with state=B
  new Command#3(prototype)
Provider:       process(C) -> Command#3(prototype) ran with state=C
  new Command#4(prototype)
Provider:       process(D) -> Command#4(prototype) ran with state=D

== 9. Pitfall: a prototype scoped proxy ==
bean names = scopedTarget.command, command
  new Command#1(proxied)
  new Command#2(proxied)
process(A) -> Command#2(proxied) ran with state=null
  new Command#3(proxied)
  new Command#4(proxied)
process(B) -> Command#4(proxied) ran with state=null
```

The rest of this README explains every line.

---

## 1. The problem: a prototype injected into a singleton

```java
@Component
public class FieldCommandManager implements CommandManager {
    private final Command command;
    public FieldCommandManager(Command command) { this.command = command; }
    ...
}
```

```
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
process(B) -> Command#1(prototype) ran with state=B
process(C) -> Command#1(prototype) ran with state=C
```

The `command` bean really is a prototype: every `getBean("command")` creates a new one (the test
`aPrototypeInjectedIntoASingletonIsCreatedOnce` checks that a later `getBean` returns `Command#2`).
But `FieldCommandManager` is a singleton, created once during `refresh()`, and its constructor is
the only moment the container resolves its dependencies. The container did create a new
`Command` for it, exactly one, and that one is shared by every call.

Scope belongs to a **bean definition**, and it controls what happens when someone **asks the
container**. Once a reference is stored in a field, nobody asks again. So the question is only
*how* the singleton should ask again: the next sections are three answers.

For a `Command` with state this is more than wasteful. Two threads calling `process` at the same
time would overwrite each other's state on the same object.

`close():` is followed by nothing. `Command.close()` is the inferred destroy method of its `@Bean`,
but **the container never destroys prototypes**: it hands each one out and forgets it. Compare
section 4, where the singleton is closed.

## 2. `ApplicationContextAware`: ask the container yourself

```java
public class AwareCommandManager implements CommandManager, ApplicationContextAware {
    public void setApplicationContext(ApplicationContext ctx) { this.applicationContext = ctx; }
    public String process(Object state) {
        Command command = applicationContext.getBean(Command.class);
        ...
```

```
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
process(B) -> Command#2(prototype) ran with state=B
```

A new `Command` per call, created right when it's needed. It works, and it's what everything else
in this module does under the hood. The docs reject it because the business class now
**implements a Spring interface and does its own lookup**: it is no longer inversion of control,
it's a service locator. It can't be unit-tested without a context (or a mocked
`ApplicationContext`), and the dependency on `Command` is hidden inside a method body instead of
showing up in the constructor.

`setApplicationContext` is called by the `ApplicationContextAwareProcessor`, a `BeanPostProcessor`
the context registers itself, before any init callback (`@PostConstruct`, `afterPropertiesSet`).

## 3. `@Lookup` by return type

```java
@Component
public abstract class LookupCommandManager implements CommandManager {
    public String process(Object state) {
        Command command = createCommand();
        ...
    }
    @Lookup
    protected abstract Command createCommand();
}
```

```
declared class abstract?      true
actual class                  = LookupCommandManager$$SpringCGLIB$$0
its superclass                = LookupCommandManager
ctx.getType(..)               = LookupCommandManager$$SpringCGLIB$$0
overrides on registered def   = []
overrides on merged def       = [LookupOverride for method 'createCommand']
abstract @Component without @Lookup scanned? false
  new Command#1(prototype)
process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
...
```

The class is abstract and has no Spring API except one annotation, yet the bean is a working
object that returns a fresh `Command` every call. Here is what the container did, in order:

1. **Scanning.** `ClassPathScanningCandidateComponentProvider.isCandidateComponent(..)` normally
   rejects abstract classes. Its rule is "independent, and either concrete **or abstract with
   `@Lookup` methods**". So `LookupCommandManager` is registered and `AbstractWithoutLookup`, also
   abstract and also a `@Component`, is not (`containsBean = false`).
   (Registering the abstract class explicitly, `new AnnotationConfigApplicationContext(...,
   LookupCommandManager.class)`, works too, see the test
   `registeringTheAbstractClassDirectlyWorksToo`.)
2. **Detection.** `AutowiredAnnotationBeanPostProcessor` (a `SmartInstantiationAwareBeanPostProcessor`)
   finds `@Lookup` methods in `checkLookupMethods(..)`, walking the class and its superclasses. In
   7.1 that runs from both `determineBeanType(..)` (type prediction) and
   `determineCandidateConstructors(..)` (just before instantiation). For each method it adds a
   `LookupOverride(method, value)` to the **merged** `RootBeanDefinition`'s `MethodOverrides`. The
   definition you registered isn't touched, which is why `getBeanDefinition(..)` shows `[]` and
   `getMergedBeanDefinition(..)` shows the override.
3. **Type prediction.** Because the override is known early, `determineBeanType` returns the
   generated subclass, and `ctx.getType("lookupCommandManager")` already reports
   `LookupCommandManager$$SpringCGLIB$$0`.
4. **Instantiation.** The factory's instantiation strategy is a `CglibSubclassingInstantiationStrategy`
   (the default in `AbstractAutowireCapableBeanFactory`), which extends
   `SimpleInstantiationStrategy`. `SimpleInstantiationStrategy.instantiate(..)` checks
   `bd.hasMethodOverrides()`: without overrides it calls the constructor reflectively, with them it
   calls `instantiateWithMethodInjection(..)`, which the CGLIB subclass implements by generating a
   subclass of the bean class and instantiating that.
5. **The call.** The subclass routes `createCommand()` to a `LookupOverrideMethodInterceptor`.
   With no bean name in `@Lookup`, it does
   `beanFactory.getBeanProvider(ResolvableType.forMethodReturnType(method)).getObject()`, so the
   lookup is by the **generic** return type (a `List<Command>` or `Repo<User>` return type is
   resolved with its generics). With a name it does `beanFactory.getBean(name)`.

So `@Lookup` is the `getBean` call from section 2, written for you in a generated subclass.
`ClassUtils.getUserClass(bean)` gives back `LookupCommandManager`, which is what you'd use in
logging or `instanceof`-like checks.

> **Correction to the lesson.** The lesson said `SimpleInstantiationStrategy` "hands off" to
> `CglibSubclassingInstantiationStrategy`. It's the other way round in terms of types: the factory
> already uses the CGLIB strategy, and the base class's `instantiate(..)` calls the
> `instantiateWithMethodInjection(..)` hook that the subclass overrides. The lesson also put
> detection only in `determineCandidateConstructors`; in 7.1 `determineBeanType` triggers it first.

## 4. A singleton target returns the same instance

Same `LookupCommandManager`, but `SingletonCommandConfig` defines `command` without `@Scope`:

```
  new Command#1(singleton)
process(A) -> Command#1(singleton) ran with state=A
process(B) -> Command#1(singleton) ran with state=B
process(C) -> Command#1(singleton) ran with state=C
close():
  Command#1(singleton) closed
```

`@Lookup` doesn't create anything. It calls `getBean`, and `getBean` on a singleton returns the
cached instance. The "fresh object" comes entirely from the **target bean's scope**, which is why
the docs warn you to deploy the target as a prototype if that's what you need. The same rule makes
`@Lookup` useful with other scopes: with a request-scoped target it returns the current request's
instance.

`Command#1(singleton) closed` appears on `close()` because the context owns its singletons and runs
their destroy methods. Section 1 printed no such line for prototypes.

## 5. By name, and an ambiguous lookup by type

`TwoCommandsConfig` defines two prototypes, `routineCommand` and `urgentCommand`.

```java
@Lookup("urgentCommand")
protected abstract Command createCommand();   // NamedLookupCommandManager

@Lookup
protected abstract Command createCommand();   // TypeLookupCommandManager
```

```
context started; both managers exist
  new Command#1(urgent)
by name -> Command#1(urgent) ran with state=A
by type -> FAILED at call time: NoUniqueBeanDefinitionException
  message: No qualifying bean of type 'dev.shermuhammad.ioc.beans.Command' available: expected single matching bean but found 2: routineCommand,urgentCommand
```

The by-name lookup is a plain `getBean("urgentCommand")`. The by-type one is ambiguous, but look
at the first line: the context **started fine**. A constructor parameter of type `Command` would
have failed `refresh()`. A lookup method is only a recipe for a later `getBean`, so nothing is
resolved until `process(..)` runs, and the error surfaces in production code on the first call.
The usual tie-breakers apply to that call (`@Primary`, `@Fallback`, `defaultCandidate = false`),
because it goes through `getBeanProvider(..).getObject()`. A `@Qualifier` on the lookup method
does **not**: there is no injection point to carry it. Name the bean in `@Lookup("..")` instead.

The docs call naming the bean the XML way and the return type "more idiomatic". That's true when
there is one candidate. With several, the name is the only selector a lookup method has.

## 6. The same class, scanned vs returned from a `@Bean` method

```java
@Component
public class ConcreteLookupCommandManager implements CommandManager {
    ...
    @Lookup
    protected Command createCommand() {
        throw new UnsupportedOperationException("createCommand() was not overridden by Spring");
    }
}

@Bean
public ConcreteLookupCommandManager manager() { return new ConcreteLookupCommandManager(); }
```

```
scanned:  class = ConcreteLookupCommandManager$$SpringCGLIB$$0
  new Command#1(prototype)
scanned:  process(A) -> Command#1(prototype) ran with state=A
@Bean:    class = ConcreteLookupCommandManager
@Bean:    process(A) -> UnsupportedOperationException: createCommand() was not overridden by Spring
```

First, the class is **concrete** and so is the method. That's allowed: the docs' signature is
`<public|protected> [abstract] <return-type> name(..)`, and a concrete method simply gets
overridden. The body is a fallback that only runs when Spring didn't override it.

Scanned, it works. From a `@Bean` method, the bean is the plain class and the method body runs.
**You** wrote `new ConcreteLookupCommandManager()`, so the container only calls your factory
method and takes whatever it returns. The CGLIB path in section 3 lives in the
constructor-instantiation branch (`instantiateBean` / `autowireConstructor`); a definition with a
factory method goes through `instantiateUsingFactoryMethod`, which never asks for a subclass. The
test `lookupIsIgnoredOnAnInstanceReturnedFromABeanMethod` shows that not even a `LookupOverride` is
recorded for `manager`. There is **no warning** in the log: nothing in the output above comes from
Spring.

With an abstract class you'd notice at compile time, because you can't `new` it. A concrete
fallback like `return null;` hides the problem until a `NullPointerException`, which is why making
the body throw is a good habit if you use concrete lookup methods.

## 7. Beyond the docs: a lookup method with arguments

The docs give the signature as `theMethodName(no-arguments)`. The interceptor is more generous:
`Object[] argsToUse = (args.length > 0 ? args : null)`, then `getBean(name, args)` or
`getBeanProvider(type).getObject(args)`.

```java
@Lookup
protected abstract Command createCommand(String label);     // ArgsCommandManager

@Bean @Scope("prototype")
public Command command(String label) { return new Command(label); }   // ArgsCommandConfig
```

```
  new Command#1(first)
process("first", A)  -> Command#1(first) ran with state=A
  new Command#2(second)
process("second", B) -> Command#2(second) ran with state=B
```

There is no `String` bean in the context. The arguments are **explicit args** that replace
autowiring of the factory method's parameters (or select a matching constructor for a scanned
class). This only makes sense for prototypes: a singleton is created once, so later arguments are
ignored. `ObjectProvider.getObject(Object... args)` does the same thing.

## 8. `ObjectProvider` and `jakarta.inject.Provider`, from `@Bean` methods

```java
@Bean
public ProviderCommandManager providerManager(ObjectProvider<Command> commands) {
    return new ProviderCommandManager(commands);
}

@Bean
public JakartaProviderCommandManager jakartaManager(Provider<Command> commands) {
    return new JakartaProviderCommandManager(commands);
}
```

```
ObjectProvider: class = ProviderCommandManager
  new Command#1(prototype)
ObjectProvider: process(A) -> Command#1(prototype) ran with state=A
  new Command#2(prototype)
...
Provider:       process(D) -> Command#4(prototype) ran with state=D
```

A new `Command` per call, from managers created in `@Bean` methods, which is exactly where
section 6 failed. The provider is injected **once**, like any dependency, but it's a small handle
that calls `getBean` each time `getObject()` / `get()` is called. No subclass is generated (the
class is printed as plain `ProviderCommandManager`), so the class can be `final`, can be a record,
and unit tests just pass a lambda: `new ProviderCommandManager(...)` with a stub provider, or
`new JakartaProviderCommandManager(() -> new Command("test"))`.

`DefaultListableBeanFactory.resolveDependency(..)` recognises both types: for `ObjectFactory` /
`ObjectProvider` it returns a `DependencyObjectProvider`, and for `jakarta.inject.Provider` (if the
class is on the classpath) a `Jsr330Provider` built on top of it. `ObjectProvider` also offers
`getIfAvailable()`, `getIfUnique()`, `stream()` and `orderedStream()`; `Provider` only has `get()`,
but keeps the class free of Spring imports.

| | `getBean` + `ApplicationContextAware` | `@Lookup` | `ObjectProvider<T>` | `Provider<T>` |
|---|---|---|---|---|
| Spring API in the class | interface + `ApplicationContext` | one annotation | one type | none (`jakarta.inject`) |
| Works on a `@Bean`-returned instance | yes | **no, silently** | yes | yes |
| Class/method can be `final` | yes | no | yes | yes |
| Dependency visible in the constructor | no | no | yes | yes |
| Unit test without Spring | mock the context | subclass it yourself | pass a stub | pass a lambda |
| Ambiguity detected | at call time | at call time | at call time | at call time |

## 9. Pitfall: a prototype scoped proxy

`ScopedProxyConfig` keeps the injected-field design from section 1 but puts the prototype behind a
proxy:

```java
@Bean
@Scope(value = ConfigurableBeanFactory.SCOPE_PROTOTYPE, proxyMode = ScopedProxyMode.TARGET_CLASS)
public Command command() { return new Command("proxied"); }
```

```
bean names = scopedTarget.command, command
  new Command#1(proxied)
  new Command#2(proxied)
process(A) -> Command#2(proxied) ran with state=null
```

`proxyMode` registers two beans: the real definition renamed to **`scopedTarget.command`**, and a
singleton **`command`** that is a CGLIB proxy. `FieldCommandManager` gets the proxy. Every method
call on the proxy does `getBean("scopedTarget.command")` and delegates, and for a prototype that's
**a new object per call**. So `command.setState("A")` went to `Command#1`, `command.execute()` to
`Command#2`, which never had any state. Scoped proxies suit request and session scopes, where
every call in the same request reaches the same target. For prototypes, use `@Lookup` or a
provider, which give you **one instance you can keep using** for the whole operation.

(The proxy instance itself prints nothing: CGLIB proxies are created with Objenesis, without
running `Command`'s constructor.)

---

## Summary

| Approach | New `Command` per `process(..)`? | Notes |
|---|---|---|
| Constructor/field injection | no, one forever | the stale prototype |
| `ApplicationContextAware` + `getBean` | yes | couples the class to Spring |
| `@Lookup` (scanned or registered class) | yes, if the target is a prototype | CGLIB subclass; class and method not `final` |
| `@Lookup` with a singleton target | no | the target's scope decides |
| `@Lookup` by type, two candidates | fails | `NoUniqueBeanDefinitionException` **at call time** |
| `@Lookup` on a `@Bean`-returned instance | no, body runs | silently ignored |
| `@Lookup` method with parameters | yes | args go to `getBean(.., args)` |
| `ObjectProvider<T>` / `Provider<T>` | yes | no subclass; works everywhere |
| Prototype scoped proxy | yes, **per method call** | `setState` and `execute` hit different objects |

## Pitfalls (beyond the docs)

- **`final` is half an error.** A `final` class with a `@Lookup` method fails at startup with
  `Cannot subclass final class ..`. A `final` **method** doesn't fail at all: CGLIB generates the
  subclass but can't override the method, so your body runs (the test
  `aFinalLookupMethodIsSilentlyNotOverridden` gets `null`). Kotlin classes are final by default;
  the `kotlin-spring` plugin opens `@Component` classes, which is why this usually works there.
- **Package-private lookup methods.** The docs say `public` or `protected`. CGLIB can override a
  package-private method only when the generated class lands in the same package and class loader,
  so stick to the documented modifiers.
- **Prototypes are never destroyed.** Neither `@PreDestroy` nor an inferred `close()` runs for a
  prototype (section 1 vs section 4). If each `Command` holds a resource, the caller of
  `createCommand()` must release it.
- **Errors move from startup to runtime.** A missing or ambiguous target is found only when the
  lookup method or `getObject()` runs. Section 5's context started without complaint. Cover each
  lookup method with a test that actually calls it.
- **AOP proxies on top.** If the `@Lookup` bean is also advised (say `@Transactional`), you get a
  JDK or CGLIB **AOP proxy** around a **CGLIB lookup subclass**. `getClass()` then shows the outer
  proxy; use `AopUtils.getTargetClass(..)` / `ClassUtils.getUserClass(..)` for the real type.
- **`ServiceLocatorFactoryBean`** (mentioned at the end of the docs section) generates an
  implementation of your own factory interface (`CommandFactory.getCommand(String name)`). It
  predates `ObjectProvider` and is rarely seen in new code.
- **Spring Boot changes nothing here.** It scans with the same
  `ClassPathScanningCandidateComponentProvider` and uses the same instantiation strategy. What
  changes in Boot apps is style: constructor injection of `ObjectProvider<T>` is what Boot's own
  auto-configurations use, and it's the default choice today.

## Things to try

1. **Prototype scope on the manager.** Put `@Scope("prototype")` on `FieldCommandManager` and run
   section 1 again, calling `ctx.getBean(FieldCommandManager.class).process(..)` each time instead
   of reusing one manager. Predict the `Command` numbers. Why does this "fix" spread to every
   class that injects `FieldCommandManager`?
2. **A qualifier on the lookup method.** In `TypeLookupCommandManager`, add
   `@Qualifier("urgentCommand")` to `createCommand()` and run section 5. Predict whether it
   resolves the ambiguity. Then put `@Primary` on `routineCommand()` and predict again.
3. **A generic return type.** Add `interface Handler<T>` with two prototype beans,
   `Handler<String>` and `Handler<Integer>`, and an abstract manager with
   `@Lookup protected abstract Handler<String> handler();`. Predict whether it's ambiguous, given
   section 3, step 5.
4. **Wrong arguments.** In `ArgsCommandManager`, call `createCommand(42)` with an `Integer`
   parameter instead of `String`. Predict the exception and which part of the container throws it.
   What happens if `ArgsCommandConfig`'s bean is a singleton and you call `createCommand` twice
   with different labels?
5. **`@Lookup` + `@Transactional`-like advice.** Add `spring-aop` advice with
   `ProxyFactory` or `@EnableAspectJAutoProxy` (needs `aspectjweaver`) around
   `LookupCommandManager.process`. Print `getClass()`, `getClass().getSuperclass()` and
   `ClassUtils.getUserClass(..)`. How many generated classes are there?

## References

- [Method Injection](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-method-injection.html)
  (reference docs, XML examples plus `@Lookup`)
- [Scoped Beans as Dependencies](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html#beans-factory-scopes-other-injection)
  (scoped proxies)
- [`@Lookup` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/annotation/Lookup.html)
- [`ObjectProvider` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/ObjectProvider.html)
- [`CglibSubclassingInstantiationStrategy` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/CglibSubclassingInstantiationStrategy.html)
- [`AutowiredAnnotationBeanPostProcessor` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/annotation/AutowiredAnnotationBeanPostProcessor.html)
  (`@Lookup` processing)
- [`ServiceLocatorFactoryBean` Javadoc](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/ServiceLocatorFactoryBean.html)
- [Spring blog: Method Injection (2004)](https://spring.io/blog/2004/08/06/method-injection/)

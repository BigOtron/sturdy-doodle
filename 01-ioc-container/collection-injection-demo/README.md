# Collection Injection: `List`, `Set`, `Map`, arrays and `Properties` as dependencies

The reference docs' "Collections" section (under *Dependencies and Configuration in Detail*)
shows how to fill a `List`, `Set`, `Map` or `Properties` property with values and bean
references. In Java configuration there are really **two different things** hiding behind that:

1. **Collections you write yourself.** You know the elements, so you build the collection with
   plain Java inside a `@Bean` method. Spring does nothing special.
2. **Collections Spring fills for you.** You ask for `List<Notifier>` and Spring injects **every
   bean of type `Notifier`**, sorted by `@Order`. This is the one with the interesting rules.

This module shows both, then the edge cases: what happens when no bean matches, the trap where a
bean that *is* a `List<String>` gets ignored, and how a `"8080,8081"` property becomes a
`List<Integer>`.

It shows:

- that a `@Bean` method is the Java equivalent of the docs' literal `<list>`, `<set>`, `<map>` and
  `<props>`, including **references to other beans** inside the collection;
- that `List<T>`, `T[]`, `Set<T>`, `Map<String, T>` and `ObjectProvider<T>` all collect
  **every bean of type `T`**, and that only **`List`, arrays and `orderedStream()`** are sorted
  by `@Order`; `Set`, `Map` and `stream()` keep registration order;
- that `@Order` works on a **`@Bean` method** as well as on a class;
- that an **empty match** gives `[]` to a constructor but **fails** an `@Autowired` field;
- the trap: injecting `List<String>` gives you **all `String` beans**, not your `List<String>`
  bean, unless you name it (`@Qualifier` or a matching field name);
- that converting `"8080,8081"` to `List<Integer>` **needs a `ConversionService`**.

No XML anywhere: everything uses `@Bean`, `@Configuration`, `registerBean` and
`AnnotationConfigApplicationContext`. Section 7 says which parts of the docs page you can skip
because they only exist in XML.

Versions: Spring Framework **7.1.0** (`spring-context`, set in the `java-conventions` plugin in
`buildSrc`), Java 17 toolchain, JUnit 5 for the tests. No extra dependencies.

## Module layout

| File | Purpose |
|---|---|
| [App](src/main/java/dev/shermuhammad/ioc/App.java) | `main`: one small context per scenario, printing what got injected. |
| [LiteralCollectionsConfig](src/main/java/dev/shermuhammad/ioc/config/LiteralCollectionsConfig.java) | Builds a `Properties`, `List`, `Map` and `Set` by hand in a `@Bean` method (section 1). |
| [ServerSettings](src/main/java/dev/shermuhammad/ioc/beans/literal/ServerSettings.java), [Database](src/main/java/dev/shermuhammad/ioc/beans/literal/Database.java) | The docs' `moreComplexObject` and the `myDataSource` bean it references. |
| [Notifier](src/main/java/dev/shermuhammad/ioc/beans/notify/Notifier.java) | The element type for section 2. |
| [EmailNotifier](src/main/java/dev/shermuhammad/ioc/beans/notify/EmailNotifier.java), [SmsNotifier](src/main/java/dev/shermuhammad/ioc/beans/notify/SmsNotifier.java), [PushNotifier](src/main/java/dev/shermuhammad/ioc/beans/notify/PushNotifier.java) | Three implementations: `@Order(2)`, `@Order(1)`, and no order. |
| [SlackNotifier](src/main/java/dev/shermuhammad/ioc/beans/notify/SlackNotifier.java), [NotifierConfig](src/main/java/dev/shermuhammad/ioc/config/NotifierConfig.java) | A fourth one, with `@Order(0)` on its **`@Bean` method** instead of its class. |
| [NotificationHub](src/main/java/dev/shermuhammad/ioc/beans/notify/NotificationHub.java) | Asks for all notifiers as `List`, array, `Set`, `Map` and `ObjectProvider`. |
| [Plugin](src/main/java/dev/shermuhammad/ioc/beans/empty/Plugin.java) | An interface with no beans at all (section 3). |
| [CtorPlugins](src/main/java/dev/shermuhammad/ioc/beans/empty/CtorPlugins.java), [FieldPlugins](src/main/java/dev/shermuhammad/ioc/beans/empty/FieldPlugins.java), [OptionalFieldPlugins](src/main/java/dev/shermuhammad/ioc/beans/empty/OptionalFieldPlugins.java) | `List<Plugin>` through a constructor, a required field, an optional field and an `ObjectProvider`. |
| [ColorsConfig](src/main/java/dev/shermuhammad/ioc/config/ColorsConfig.java) | A `List<String>` bean called `colors` and an unrelated `String` bean (section 4). |
| [Palette](src/main/java/dev/shermuhammad/ioc/beans/trap/Palette.java), [NamedFieldPalette](src/main/java/dev/shermuhammad/ioc/beans/trap/NamedFieldPalette.java) | Ask for `List<String>` by type, by `@Qualifier`, and through a field named `colors`. |
| [PortsHolder](src/main/java/dev/shermuhammad/ioc/beans/convert/PortsHolder.java) | `@Value("${server.ports}") List<Integer>` (section 5). |
| [CollectionInjectionTest](src/test/java/dev/shermuhammad/ioc/CollectionInjectionTest.java) | 13 tests: every line of `main`, plus "each injection point gets its own list" and "the collection bean is used when no element beans exist". |

Run it from the repository root:

```bash
./gradlew :01-ioc-container:collection-injection-demo:run
./gradlew :01-ioc-container:collection-injection-demo:test
```

## Output

This is real output from running the code on Spring Framework 7.1.0 (standard output only;
Spring's own `WARNING: Exception encountered during context initialization` lines go to
standard error):

```
== 1. Collections you write yourself: plain Java in a @Bean method ==
adminEmails.support   = support@example.org
someList              = [a list element followed by a reference, Database@bean]
someMap               = {an entry=just some string, a ref=Database@bean}
someSet               = [just some string, Database@bean]
list holds the bean?  = true

== 2. Collections Spring fills for you: every bean of the element type ==
registration order    = [emailNotifier, smsNotifier, pushNotifier, slackNotifier]
List<Notifier>        = [slack, sms, email, push]  ArrayList
Notifier[]            = [slack, sms, email, push]
Set<Notifier>         = [email, sms, push, slack]  LinkedHashSet
Map<String, Notifier> = {emailNotifier=email, smsNotifier=sms, pushNotifier=push, slackNotifier=slack}  LinkedHashMap
provider.stream()     = [email, sms, push, slack]
provider.orderedStream= [slack, sms, email, push]

== 3. No beans of the element type ==
constructor List<Plugin>           = []
@Autowired(required=false) field   = null
ObjectProvider<Plugin>.stream()    = []
@Autowired field List<Plugin>      FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: No qualifying bean of type 'java.util.List<dev.shermuhammad.ioc.beans.empty.Plugin>' available: expected at least 1 bean which qualifies as autowire candidate. Dependency annotations: {@org.springframework.beans.factory.annotation.Autowired(required=true)}

== 4. Trap: a bean that IS a List<String> ==
List<String> by type              = [collection-demo]
@Qualifier("colors") List<String> = [red, green, blue]
field named 'colors'              = [red, green, blue]

== 5. Strongly-typed elements: "8080,8081" -> List<Integer> ==
-- without a ConversionService:
FAILED: UnsatisfiedDependencyException
  root cause: NumberFormatException: For input string: "8080,8081"
-- with a DefaultConversionService bean named "conversionService":
ports = [8080, 8081], ports.get(0) + 1 = 8081
```

The rest of this README explains every line.

---

## 1. Collections you write yourself

The docs' first example sets four properties on one bean: `Properties`, `List`, `Map` and
`Set`, mixing plain values with a reference to the `myDataSource` bean. In Java config that's
just a `@Bean` method
([LiteralCollectionsConfig](src/main/java/dev/shermuhammad/ioc/config/LiteralCollectionsConfig.java)):

```java
@Bean
public ServerSettings serverSettings(Database myDataSource) {      // the "ref" to another bean
    Properties adminEmails = new Properties();
    adminEmails.setProperty("support", "support@example.org");
    ...
    List<Object> someList = List.of("a list element followed by a reference", myDataSource);

    Map<String, Object> someMap = new LinkedHashMap<>();            // keeps insertion order
    someMap.put("an entry", "just some string");
    someMap.put("a ref", myDataSource);
    ...
    return new ServerSettings(adminEmails, someList, someMap, someSet);
}
```

```
adminEmails.support   = support@example.org
someList              = [a list element followed by a reference, Database@bean]
someMap               = {an entry=just some string, a ref=Database@bean}
someSet               = [just some string, Database@bean]
list holds the bean?  = true
```

There is no Spring mechanism here at all. Spring calls your method, and the method builds
ordinary Java collections. The only Spring part is the **method parameter** `Database
myDataSource`: Spring resolves it like any other dependency, so the element in the list is the
real singleton (`list holds the bean? = true`).

Two things the XML version did for you that you now choose yourself:

- **Order.** XML's `<map>` and `<set>` produced a `LinkedHashMap` / `LinkedHashSet`.
  `Map.of(..)` and `Set.of(..)` have **unspecified iteration order**, so use the `Linked*`
  types when order matters (config that gets printed, a chain of handlers).
- **Nulls and mutability.** `List.of`, `Set.of` and `Map.of` reject `null` and are immutable.
  XML's collections were mutable. Usually immutable is what you want for configuration.

`Properties` is just a `Map<Object, Object>` of strings. In real apps you rarely build one by hand;
values like these come from `application.properties` through `@Value` or
`@ConfigurationProperties` (Boot).

## 2. Collections Spring fills for you

This is the part that does real work. [NotificationHub](src/main/java/dev/shermuhammad/ioc/beans/notify/NotificationHub.java)
asks for "all notifiers" in five shapes:

```java
public NotificationHub(List<Notifier> list, Notifier[] array, Set<Notifier> set,
                       Map<String, Notifier> map, ObjectProvider<Notifier> provider) { ... }
```

The four notifiers are registered in this order, with these orders:

| Bean | Registered | `@Order` | Where the order comes from |
|---|---|---|---|
| `emailNotifier` | 1st | 2 | class |
| `smsNotifier` | 2nd | 1 | class |
| `pushNotifier` | 3rd | none (= `Ordered.LOWEST_PRECEDENCE`) | |
| `slackNotifier` | 4th | 0 | the **`@Bean` method** in [NotifierConfig](src/main/java/dev/shermuhammad/ioc/config/NotifierConfig.java) |

```
registration order    = [emailNotifier, smsNotifier, pushNotifier, slackNotifier]
List<Notifier>        = [slack, sms, email, push]  ArrayList
Notifier[]            = [slack, sms, email, push]
Set<Notifier>         = [email, sms, push, slack]  LinkedHashSet
Map<String, Notifier> = {emailNotifier=email, smsNotifier=sms, pushNotifier=push, slackNotifier=slack}  LinkedHashMap
provider.stream()     = [email, sms, push, slack]
provider.orderedStream= [slack, sms, email, push]
```

### What the container does

Every injection point goes through `DefaultListableBeanFactory.doResolveDependency(..)`. In
7.1.0 the steps relevant here are, in order:

```
doResolveDependency(descriptor)
 ├─ step 2: @Value on the injection point?  → resolve the string, convert, done   (section 5)
 ├─ step 3: name shortcut: does the field name / @Qualifier name a bean of the
 │          right type?  → inject that bean, done                                  (section 4)
 ├─ step 4a: resolveMultipleBeans(..)
 │    the declared type is T[], Collection/List/Set<T>, Map<String, T> or a stream?
 │      findAutowireCandidates(T)  → all beans of type T (registration order)
 │      none?  → return null, fall through to 4b
 │      convert to the declared type (ArrayList, LinkedHashSet, LinkedHashMap, array)
 │      sort ONLY if the result is an array or a List
 ├─ step 4b: findAutowireCandidates(the declared type itself)  → a bean that IS a List etc.
 └─ nothing at all → NoSuchBeanDefinitionException if required, else null       (section 3)
```

Reading the output against that:

- **`List` and arrays are sorted.** `resolveMultipleBeans` sorts the result with the factory's
  dependency comparator (`AnnotationAwareOrderComparator`, which an
  `AnnotationConfigApplicationContext` installs). It reads `Ordered.getOrder()`, then `@Order`,
  then `@jakarta.annotation.Priority` (only if that class is on the classpath). Lower value
  first; beans without an order go **last**, so `push` ends up at the end.
- **`@Bean` methods count.** `slackNotifier`'s class has no annotation, yet it comes first. For a
  bean from a factory method, the comparator looks at the **factory method's** `@Order`. That's
  why `@Order` on a `@Bean` method is the way to order beans whose class you don't own.
- **`Set` and `Map` aren't sorted.** The source only sorts `List` results. A `LinkedHashSet` and a
  `LinkedHashMap` keep the order in which `findAutowireCandidates` found the beans, which is
  bean definition **registration order**. So don't rely on `@Order` for a `Map<String, T>`;
  if you need both "by name" and "in order", inject a `List` and build the map yourself.
- **Map keys are bean names**, and the key type must be `String`. A `Map<Long, Notifier>`
  doesn't collect anything: `resolveMultipleBeans` returns `null` and Spring looks for a bean
  that *is* a `Map<Long, Notifier>`.
- **`ObjectProvider`** resolves lazily, on each call. `stream()` is unsorted (registration
  order); `orderedStream()` sorts like a `List`. Use it when you want the collection to reflect
  beans as they are at call time, or want no failure when there are none.

### `@Order` doesn't decide creation order

`@Order` only sorts the injected collection. It does **not** change when the beans are created.
All four notifiers are still created in registration order by `preInstantiateSingletons()`
(see [eager-vs-lazy-initialization-demo](../eager-vs-lazy-initialization-demo/README.md)). To
force creation order, use a real dependency or `@DependsOn`.

### Each injection point gets a new collection

`injectedListIsANewCollectionEveryTime` in the test registers two hubs. Their `list`
fields are **different `ArrayList` objects** holding the **same singleton elements**. The
collection is built at injection time and isn't a bean, so mutating your copy affects nobody
else, and adding a `Notifier` bean later (say, in a child context) doesn't update it.

## 3. No beans of the element type

[Plugin](src/main/java/dev/shermuhammad/ioc/beans/empty/Plugin.java) has no implementations.

```
constructor List<Plugin>           = []
@Autowired(required=false) field   = null
ObjectProvider<Plugin>.stream()    = []
@Autowired field List<Plugin>      FAILED: UnsatisfiedDependencyException
  root cause: NoSuchBeanDefinitionException: No qualifying bean of type 'java.util.List<dev.shermuhammad.ioc.beans.empty.Plugin>' available: expected at least 1 bean which qualifies as autowire candidate. ...
```

The same type gives three different results:

| Injection point | No beans found |
|---|---|
| `@Autowired` field or setter (required) | **fails** with `NoSuchBeanDefinitionException` |
| `@Autowired(required = false)` field | stays **`null`** (the field isn't touched) |
| `ObjectProvider<T>` | empty `stream()`, `getIfAvailable()` returns `null` |
| parameter of the **only** constructor or a `@Bean` method | **empty collection** `[]` |

The constructor case is the surprising one. "No bean" is required by default, so why doesn't it
fail? `ConstructorResolver.resolveAutowiredArgument(..)` catches the
`NoSuchBeanDefinitionException` and, when there's no other constructor to try (the `fallback`
flag: a single constructor or factory method), returns an empty array, collection or map
instead:

```java
// ConstructorResolver, Spring 7.1.0
catch (NoSuchBeanDefinitionException ex) {
    if (fallback) {
        // Single constructor or factory method -> let's return an empty array/collection
        // for example, a vararg or a non-null List/Set/Map parameter.
        ...
```

That's why the common "plugin" pattern `public PluginRegistry(List<Plugin> plugins)` just works
when nobody provides a plugin, and why the same thing written as an `@Autowired` field breaks.
Constructor injection is the better choice here anyway: you get a non-null, final list.

## 4. The trap: a bean that *is* a `List<String>`

[ColorsConfig](src/main/java/dev/shermuhammad/ioc/config/ColorsConfig.java) defines a bean
`colors` of type `List<String>`, plus one unrelated `String` bean, `appName`.

```java
public Palette(List<String> byType, @Qualifier("colors") List<String> byQualifier) { ... }
```

```
List<String> by type              = [collection-demo]
@Qualifier("colors") List<String> = [red, green, blue]
field named 'colors'              = [red, green, blue]
```

`byType` didn't get `colors`. Step 4a runs **before** 4b: Spring reads `List<String>` as "all
beans of type `String`", finds `appName`, and builds a one-element list from it. The bean that
actually is a `List<String>` is only considered when 4a finds **no** `String` beans
(`collectionBeanIsUsedWhenNoElementBeansExist` in the test). That also makes the result fragile:
the injection works today and silently changes the day someone adds a `String` bean.

The fix is to say which bean you mean, so step 3 (the name shortcut) wins before 4a runs:

- **`@Qualifier("colors")`**: the qualifier names a bean of a matching type, so it's injected
  directly.
- **A field named `colors`** ([NamedFieldPalette](src/main/java/dev/shermuhammad/ioc/beans/trap/NamedFieldPalette.java)):
  field names are always available, so the name matches the bean. For a **constructor
  parameter** the same only works if the code is compiled with `-parameters`. Spring 6.1
  removed the old bytecode-based name discovery, and Gradle doesn't add `-parameters` by default;
  that's why `Palette` uses `@Qualifier`.
- **`@Resource(name = "colors")`** (needs `jakarta.annotation-api`): lookup by name first, which
  is what the reference docs recommend for collection beans.

The name shortcut in step 3 is how this works in 7.1.0 (it was added in 6.2). On 6.1 and earlier,
the name was only a tie-breaker among several single candidates, so on old versions use
`@Qualifier` or `@Resource`.

A cleaner design avoids the problem entirely: don't make a bare `List<String>` a bean. Wrap it in
a small type (`record Colors(List<String> values)`) and inject that.

## 5. Strongly typed elements: `"8080,8081"` to `List<Integer>`

The docs' "strongly-typed collection" example is about converting **string values** into the
collection's generic element type. In Java config you write typed values directly, so this
only matters when the values come from **properties**:

```java
public PortsHolder(@Value("${server.ports}") List<Integer> ports) { ... }
// server.ports=8080,8081   (a MapPropertySource added to the Environment)
```

```
-- without a ConversionService:
FAILED: UnsatisfiedDependencyException
  root cause: NumberFormatException: For input string: "8080,8081"
-- with a DefaultConversionService bean named "conversionService":
ports = [8080, 8081], ports.get(0) + 1 = 8081
```

Step 2 of `doResolveDependency` resolves the placeholder to the single string `"8080,8081"` and
hands it to the bean factory's `TypeConverter` with the target type `List<Integer>`, generics
included.

- **Without a `ConversionService`**, the converter uses only JavaBeans `PropertyEditor`s. They
  don't split on commas for a `List`: the string becomes a one-element collection, and
  converting the element `"8080,8081"` to `Integer` throws `NumberFormatException`.
- **With a `ConversionService`** registered under the bean name `conversionService` (the name
  `AbstractApplicationContext.finishBeanFactoryInitialization` looks for), the
  `StringToCollectionConverter` splits on commas and converts each element with
  `StringToNumberConverterFactory`, using the generic type. `ports.get(0) + 1` proves the
  elements really are `Integer`s and not strings that merely print like numbers.

**Spring Boot** registers `ApplicationConversionService` for you, so `@Value` lists and
`@ConfigurationProperties` with `List<Integer> ports` work out of the box there. That's the
reason this "works in Boot, fails in plain Spring". (Section 5 of
[dependency-resolution-demo](../dependency-resolution-demo/README.md) shows another case.)

## 6. Generics narrow the match

Element matching uses the **full generic type**, not just the raw class. So `List<Notifier>`
collects every notifier, while a `List<EmailNotifier>` would collect only `emailNotifier`, and
for a generic element type such as `Repository<User>`, only beans whose resolved type is
`Repository<User>` qualify. For a `@Bean` method, the factory predicts the bean's type from
the method's **declared return type** before the bean exists, so declare it as specifically as
you want it to match (`NotifierConfig` declares `Notifier`, which is enough for `List<Notifier>`).

## 7. What you can skip from the docs page

These parts of the "Collections" section exist only in XML, and you won't need them with Java
config:

- **Collection merging** (`<list merge="true">` on a child bean definition that inherits a
  parent's list). It needs XML parent/child bean definitions. In Java you simply build the
  combined collection in the `@Bean` method, or inject `List<T>` and let Spring collect beans.
- **`<value>` vs `<ref>` vs `<idref>` inside a collection.** In a `@Bean` method a value is a
  literal and a reference is a method parameter.
- **`<null/>` and empty strings as elements.** In Java you write `null` or `""` (and remember
  `List.of` rejects `null`).

---

## Summary

| You declare | Spring injects |
|---|---|
| `List<T>` / `Collection<T>` | all beans of type `T`, **sorted** by `Ordered` / `@Order` / `@Priority`, as an `ArrayList` |
| `T[]` | the same, as an array, **sorted** |
| `Set<T>` | all beans of type `T`, **registration order**, `LinkedHashSet` |
| `Map<String, T>` | bean name → bean, **registration order**, `LinkedHashMap` |
| `ObjectProvider<T>` | a lazy handle; `stream()` unsorted, `orderedStream()` sorted |
| any of the above, no matches | field/setter: **fails**; `required = false`: `null`; only constructor / `@Bean` parameter: **empty** |
| `List<String>` with a `List<String>` bean **and** `String` beans | the **`String` beans**, unless a qualifier or name picks the list bean |
| `@Value("${x}") List<Integer>` from `"1,2"` | needs a `ConversionService` (Boot has one) |

## Pitfalls (beyond the docs)

- **Adding one bean changes another bean's list.** Any new bean of type `T` (from a new
  dependency, auto-configuration, a test config) silently joins every `List<T>`. In Boot,
  auto-configured beans of a common type (`Converter`, `HandlerInterceptor`, `Filter`)
  join your list too. Log the list at startup when its contents matter.
- **No `@Order` means last, not "unordered".** Beans without an order sort to the end, in
  registration order among themselves. Two beans with the same order also keep registration order,
  which can change when you rename a class (component scanning order) or a `@Bean` method.
- **`@Order` on the wrong thing.** `@Order` on an `@Configuration` class orders that
  configuration, not the beans it defines. Put it on the `@Bean` method or the bean class.
- **Proxies keep their order.** If a bean gets an AOP proxy, the comparator still finds the
  target's `@Order` (it asks the factory for the bean's source). Implementing `Ordered`
  on the bean is the most robust option when you're unsure.
- **`Map<String, T>` isn't sorted**, as shown above. Code that iterates such a map as a "chain"
  depends on registration order.
- **Collections of collection beans.** Since 4.3 you *can* inject a bean that is itself a
  collection by type, but section 4 shows it's fragile. Prefer a wrapper type or `@Qualifier`.
- **Prototype elements.** If `T` is prototype-scoped, the list holds new instances created at
  injection time; it won't create more later. Use `ObjectProvider<T>` if you need fresh ones.

## Things to try

1. **Make `push` implement `Ordered`.** Give `PushNotifier` `implements Ordered` returning
   `-1`. Predict the `List` and `Map` lines before running. (Expect `push` first in the list;
   the map doesn't change.)
2. **Give two beans the same order.** Change `SmsNotifier` to `@Order(2)`. Which comes first,
   `sms` or `email`? Then swap the order of the classes in `ctx.register(..)` and run again.
3. **Remove the `String` bean.** Delete `appName()` from `ColorsConfig`. Predict `List<String> by
   type` (step 4a finds nothing, so 4b finds `colors`). Then add a second `List<String>` bean
   and see what step 4b does with two candidates.
4. **Constructor parameter names.** Rename `Palette`'s first parameter to `colors`, remove nothing
   else, and run. Then add `tasks.withType<JavaCompile> { options.compilerArgs.add("-parameters") }`
   to this module's `build.gradle.kts` and run again. Explain the difference with step 3.
5. **Optional with a constructor.** Add a second constructor to `CtorPlugins` (no-arg) and mark the
   `List` one `@Autowired`. Is the empty-list fallback still used? (Hint: look at what decides the
   `fallback` flag.)

## References

- [Dependencies and Configuration in Detail: Collections](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-properties-detailed.html#beans-collection-elements)
- [Using `@Autowired`](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html) (arrays, collections, maps and ordering)
- [Fine-tuning with qualifiers](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired-qualifiers.html) and [`@Resource`](https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/resource.html)
- [Spring type conversion](https://docs.spring.io/spring-framework/reference/core/validation/convert.html)
- Javadoc: [`DefaultListableBeanFactory`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/support/DefaultListableBeanFactory.html), [`ObjectProvider`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/ObjectProvider.html), [`@Order`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/core/annotation/Order.html), [`AnnotationAwareOrderComparator`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/core/annotation/AnnotationAwareOrderComparator.html), [`DefaultConversionService`](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/core/convert/support/DefaultConversionService.html)

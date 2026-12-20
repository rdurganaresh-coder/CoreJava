# 14 — Annotations, Reflection, Method Handles and Dynamic Proxies

## 1. Annotations
Metadata attached to declarations (and, since Java 8, to type uses). Annotations themselves do nothing: a compiler, an annotation processor, or code using reflection gives them meaning.

```java
@Retention(RetentionPolicy.RUNTIME)                 // SOURCE | CLASS (default) | RUNTIME
@Target({ElementType.METHOD, ElementType.TYPE})     // where it may appear
@Documented @Inherited                              // in Javadoc; inherited by SUBCLASSES (class-level only)
@Repeatable(Roles.class)                            // may appear several times (Java 8)
public @interface Role {
    String value();                                 // "value" may be used unnamed: @Role("admin")
    int priority() default 0;                       // element types: primitives, String, Class, enums, annotations, and 1-D arrays of these
    String[] tags() default {};
}
```

| Retention | Kept in | Example |
|---|---|---|
| `SOURCE` | discarded by javac | `@Override`, `@SuppressWarnings`, Lombok's annotations |
| `CLASS` | class file, not visible to reflection | some bytecode tools |
| `RUNTIME` | visible through reflection | `@Deprecated`, Spring, JPA, JUnit |

Built-in annotations: `@Override`, `@Deprecated(since, forRemoval)`, `@SuppressWarnings("unchecked"|"rawtypes"|"deprecation"|…)`, `@FunctionalInterface`, `@SafeVarargs`, `@Serial` (JDK 14).
Meta-annotations: `@Retention`, `@Target`, `@Documented`, `@Inherited`, `@Repeatable`.
Target types added in Java 8: `TYPE_USE` (`List<@NonNull String>`, `new @Interned String()`) and `TYPE_PARAMETER`. Java 16 added `RECORD_COMPONENT`, Java 9 `MODULE`.

At run time an annotation instance is a **dynamic proxy** implementing the annotation interface.

**Annotation processors** (JSR 269, `javax.annotation.processing.Processor`) run inside javac and can generate new source files: Lombok (which hacks the AST), MapStruct, Dagger, AutoValue, Immutables, Micronaut. That's compile-time "reflection" with zero run-time cost.

## 2. Reflection API cheat sheet
```java
Class<?> c = Class.forName("com.x.User");          // loads and initialises; or User.class, obj.getClass()
c.getName(), getSimpleName(), getPackageName(), getSuperclass(), getInterfaces(), getModifiers()
c.isInterface(), isEnum(), isRecord(), isSealed(), isArray(), isPrimitive(), isAnnotation(), isHidden()
c.getDeclaredFields() / getFields()                // declared = all in this class (any access); getX = public incl. inherited
c.getDeclaredMethods() / getMethods()
c.getDeclaredConstructor(String.class).newInstance("ravi")    // Class.newInstance() is deprecated
c.getRecordComponents(), getEnumConstants(), getPermittedSubclasses()

Field f = c.getDeclaredField("name");
f.setAccessible(true);                             // bypass private (subject to module rules)
f.get(obj); f.set(obj, "x"); f.getType(); f.getGenericType();
Method m = c.getMethod("greet", String.class);
m.invoke(obj, "hi");                               // InvocationTargetException wraps whatever the method throws
m.getAnnotation(Role.class); m.isAnnotationPresent(Role.class); m.getParameters()   // names need javac -parameters
```

**Reflection and modules (JDK 9+):** `setAccessible(true)` on a member of a class in a package that isn't **opened** to your module throws `InaccessibleObjectException`. JDK internals are strongly encapsulated since JDK 16/17 (JEP 403); use `--add-opens java.base/java.lang=ALL-UNNAMED` as a stopgap. **JDK 26 (JEP 500)** issues warnings when deep reflection mutates `final` fields: "prepare to make final mean final".

**Performance:** reflective calls used to be slow (access checks, boxing, varargs arrays). Since JDK 18 (JEP 416) core reflection is reimplemented on **method handles**, and with caching of the `Method` object it's reasonably fast. For hot paths: cache `Method`/`Field`, or use `MethodHandle` / `LambdaMetafactory`, or generate code (annotation processors).

## 3. Method handles (`java.lang.invoke`, Java 7)
```java
MethodHandles.Lookup lookup = MethodHandles.lookup();
MethodHandle concat = lookup.findVirtual(String.class, "concat", MethodType.methodType(String.class, String.class));
String r = (String) concat.invokeExact("a", "b");   // signature-polymorphic: exact types, JIT-inlinable when stored in a static final
MethodHandles.privateLookupIn(Target.class, lookup) // private access (respecting modules)
VarHandle  // atomic and ordered field access (used throughout java.util.concurrent)
```
Access is checked once at lookup time, not on every call, and constant method handles inline like direct calls. They're the foundation of `invokedynamic` (lambdas, string concatenation, records).

## 4. Dynamic proxies
`java.lang.reflect.Proxy.newProxyInstance(loader, interfaces, handler)` creates, at run time, a class implementing the interfaces; every call goes to `InvocationHandler.invoke(proxy, method, args)`.
```java
UserService proxy = (UserService) Proxy.newProxyInstance(
        UserService.class.getClassLoader(), new Class<?>[]{UserService.class},
        (p, method, args) -> {
            long t0 = System.nanoTime();
            try { return method.invoke(target, args); }
            catch (InvocationTargetException e) { throw e.getCause(); }   // unwrap!
            finally { log(method.getName() + " took " + (System.nanoTime() - t0)); }
        });
```
* JDK proxies work **only with interfaces**. For classes, Spring uses CGLIB/ByteBuddy subclassing (so `final` classes and methods can't be proxied).
* This is how Spring AOP (`@Transactional`, `@Cacheable`, `@Async`), JPA lazy loading, Feign/Retrofit clients, Mockito mocks and RMI stubs work.
* **Self-invocation pitfall**: a `@Transactional` method called from another method of the same bean bypasses the proxy, so no transaction starts.
* `equals`, `hashCode` and `toString` are also routed to the handler.

## 5. Building frameworks with reflection (see the code)
| File | What it shows |
|---|---|
| `MyDIContainer` | `@Component` scanning, constructor injection, `@Inject` fields, singletons, cycle detection: a mini Spring |
| `MyAopProxy` | `@Timed`, `@Retry`, `@Cached` implemented with dynamic proxies: a mini Spring AOP, including the self-invocation pitfall |
| `MyJsonSerializer` | serialises objects, records, collections, maps and enums by reflection; `@JsonIgnore`, `@JsonName`: a mini Jackson |
| `ReflectionDemo` | the API above, method handles, generic signatures, annotation inheritance, repeatable annotations |

## 6. Interview questions
1. **What can you do with reflection? What are its drawbacks?** Inspect and invoke anything at run time (frameworks, serializers, test tools). Drawbacks: slower, no compile-time checks, breaks encapsulation, blocked by modules, harder for the JIT and for native images (GraalVM needs reflection configuration).
2. **`getMethods()` vs `getDeclaredMethods()`?** Public methods including inherited ones vs all methods declared in this class only.
3. **What does `@Inherited` do?** A class-level annotation is visible on subclasses through `getAnnotation`; it doesn't apply to interfaces or methods.
4. **How does Spring's `@Transactional` work and when does it not work?** A proxy wraps the bean and starts and commits transactions around calls; self-invocation, private methods and final methods (CGLIB) bypass it.
5. **JDK dynamic proxy vs CGLIB?** Interfaces only, via `Proxy` vs a generated subclass (needs non-final classes and methods).
6. **Can reflection break a singleton?** Yes, by calling the private constructor with `setAccessible(true)`; defend by throwing in the constructor if the instance exists, or use an enum.
7. **Method handles vs reflection?** Method handles are checked once at creation, strongly typed, and inlinable by the JIT; reflection checks on each call (less so since JDK 18).

▶ Run: [`ReflectionDemo`](../src/main/java/com/javaprep/enumsannotationsreflection/ReflectionDemo.java) · [`MyDIContainer`](../src/main/java/com/javaprep/enumsannotationsreflection/MyDIContainer.java) · [`MyAopProxy`](../src/main/java/com/javaprep/enumsannotationsreflection/MyAopProxy.java) · [`MyJsonSerializer`](../src/main/java/com/javaprep/enumsannotationsreflection/MyJsonSerializer.java)

➡️ Next module: [09 — Lambdas & Functional Interfaces](../../09-functional-streams/notes/15-Lambdas-Functional-Interfaces.md)

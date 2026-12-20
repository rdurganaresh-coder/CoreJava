# 15 — Lambdas, Functional Interfaces, Method References

## 1. Lambda syntax
```java
Runnable r = () -> System.out.println("hi");
Comparator<String> c = (a, b) -> Integer.compare(a.length(), b.length());
Function<Integer, Integer> sq = x -> x * x;
BiFunction<Integer, Integer, Integer> add = (var a, var b) -> a + b;      // var params (Java 11), all or none
Supplier<List<String>> s = () -> { var l = new ArrayList<String>(); l.add("x"); return l; };   // block body
```
A lambda has no type of its own: its type comes from the **target** (a functional interface) in an assignment, method argument, return or cast context. `Object o = () -> {};` doesn't compile; `Object o = (Runnable) () -> {};` does.

## 2. How lambdas are compiled (not anonymous classes)
```
javac:  the lambda body becomes a private static method lambda$main$0 (or an instance method if it captures this)
        the creation site becomes:  invokedynamic #0:run()Ljava/lang/Runnable;   (bootstrap: LambdaMetafactory.metafactory)
run time, first execution: LambdaMetafactory spins a HIDDEN CLASS implementing Runnable whose run() calls lambda$main$0;
        the call site is linked to a factory for it
non-capturing lambda → the call site returns the SAME instance every time (a constant)
capturing lambda     → a new instance per evaluation, holding the captured values as fields
```
Benefits over anonymous classes: no `.class` file per lambda, lazy generation, and the JVM can change the strategy without recompiling. `src/main/java/.../MyLambdaFactory.java` calls `LambdaMetafactory` by hand to create a lambda the way the JVM does.

## 3. Capturing
* Locals must be **effectively final** (the value is copied).
* Instance fields and statics can be read **and** written (they're accessed through `this` or the class).
* `this` inside a lambda is the **enclosing** instance (unlike an anonymous class).
* A lambda can't declare a local with the same name as an enclosing local (no shadowing).

## 4. The `java.util.function` catalogue (43 interfaces, 6 shapes)

| Interface | Method | Shape | Composition helpers |
|---|---|---|---|
| `Supplier<T>` | `T get()` | () → T | — |
| `Consumer<T>` | `void accept(T)` | T → () | `andThen` |
| `BiConsumer<T,U>` | `void accept(T,U)` | (T,U) → () | `andThen` |
| `Function<T,R>` | `R apply(T)` | T → R | `andThen`, `compose`, static `identity()` |
| `BiFunction<T,U,R>` | `R apply(T,U)` | (T,U) → R | `andThen` |
| `UnaryOperator<T>` | `T apply(T)` | T → T | `identity()` |
| `BinaryOperator<T>` | `T apply(T,T)` | (T,T) → T | static `minBy(cmp)`, `maxBy(cmp)` |
| `Predicate<T>` | `boolean test(T)` | T → boolean | `and`, `or`, `negate`, static `not(p)` (Java 11), `isEqual(o)` |
| `BiPredicate<T,U>` | `boolean test(T,U)` | — | `and`, `or`, `negate` |

**Primitive specialisations** (avoid boxing): `IntSupplier`, `IntConsumer`, `IntFunction<R>`, `IntPredicate`, `IntUnaryOperator`, `IntBinaryOperator`, `ToIntFunction<T>`, `ToIntBiFunction<T,U>`, `IntToLongFunction`, `IntToDoubleFunction`, `ObjIntConsumer<T>`, and the same for `Long` and `Double`, plus `BooleanSupplier`.

Older functional interfaces: `Runnable`, `Callable<V>` (returns a value, throws `Exception`), `Comparator<T>`, `FileFilter`, `ActionListener`.

`f.andThen(g)` = g(f(x)); `f.compose(g)` = f(g(x)).

## 5. Method references: four kinds

| Kind | Syntax | Equivalent lambda |
|---|---|---|
| Static method | `Integer::parseInt` | `s -> Integer.parseInt(s)` |
| Instance method of a **particular object** | `System.out::println`, `str::concat` | `x -> System.out.println(x)` |
| Instance method of an **arbitrary object** of a type | `String::toUpperCase`, `String::compareToIgnoreCase` | `s -> s.toUpperCase()`, `(a, b) -> a.compareToIgnoreCase(b)` |
| Constructor | `ArrayList::new`, `int[]::new` | `() -> new ArrayList<>()`, `n -> new int[n]` |

Subtle difference: with a bound reference `obj::method`, `obj` is evaluated **once**, when the reference is created (a null `obj` throws an NPE immediately); a lambda `x -> obj.method(x)` evaluates `obj` on every call.

## 6. Writing your own functional interface
```java
@FunctionalInterface
interface TriFunction<A, B, C, R> {
    R apply(A a, B b, C c);
    default <V> TriFunction<A, B, C, V> andThen(Function<? super R, ? extends V> after) {
        return (a, b, c) -> after.apply(apply(a, b, c));
    }
}
```
Common reasons: more parameters, checked exceptions (`ThrowingFunction<T, R, E extends Exception>`), domain naming (`PriceRule`).

## 7. Functional programming ideas in Java
* **Higher-order functions**: methods that take or return functions (`Comparator.comparing(keyExtractor)`).
* **Currying**: `Function<Integer, Function<Integer, Integer>> add = a -> b -> a + b; add.apply(2).apply(3)`.
* **Memoisation**: `map.computeIfAbsent(n, this::compute)` (but not recursively on the same `HashMap`: that throws `ConcurrentModificationException` since JDK 9).
* **Laziness**: a `Supplier<T>` defers work (`logger.debug(() -> expensive())`, `Optional.orElseGet`).
* **Purity**: lambdas in streams should be side-effect-free and non-interfering.

## 8. Interview questions
1. **What is a functional interface? Is `Comparator` one with two abstract methods?** One abstract method; `Comparator.equals` overrides an `Object` method, so it doesn't count.
2. **How is a lambda different from an anonymous class?** No new scope (`this` = enclosing instance), no state, compiled via `invokedynamic` to a hidden class, non-capturing ones are cached singletons.
3. **Why must captured locals be effectively final?** The lambda copies the value; allowing later mutation would make the copy stale (and racy across threads).
4. **Four kinds of method references?** Static, bound instance, unbound instance (arbitrary object), constructor.
5. **`Function.andThen` vs `compose`?** `f.andThen(g)` runs f first; `f.compose(g)` runs g first.
6. **Can a lambda throw a checked exception?** Only if the functional interface method declares it (`Callable` does; `Function` doesn't).
7. **Output?** `Function<Integer,Integer> f = x -> x + 1, g = x -> x * 2; f.andThen(g).apply(3)` → **8**; `f.compose(g).apply(3)` → **7**.

▶ Run: [`LambdasDemo`](../src/main/java/com/javaprep/functionalstreams/LambdasDemo.java) · [`MyLambdaFactory`](../src/main/java/com/javaprep/functionalstreams/MyLambdaFactory.java)

➡️ Next: [16 — Streams API](16-Streams-API.md)

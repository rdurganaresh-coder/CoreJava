# 12 — Generics in Depth: Erasure, Bounds, Wildcards, Bridge Methods

## 1. Why generics
Before Java 5: `List list = new ArrayList(); list.add("a"); Integer i = (Integer) list.get(0);` compiled, then failed at run time with `ClassCastException`. Generics move that check to **compile time** and remove casts.

## 2. Syntax
```java
class Box<T> { private T value; T get() { return value; } void set(T v) { value = v; } }       // generic class
interface Pair<K, V> { K key(); V value(); }                                                   // generic interface
static <T extends Comparable<? super T>> T max(List<? extends T> list) { … }                   // generic method
Box<String> b = new Box<>();                                                                   // diamond (Java 7)
Collections.<String>emptyList();                                                               // explicit type argument
```
Naming convention: `T` type, `E` element, `K`/`V` key/value, `N` number, `R` result, `S`/`U` extra types.

## 3. Type erasure: how generics are implemented
The compiler checks types, then **erases** them:
* A type parameter becomes its **leftmost bound** (`T` → `Object`; `T extends Comparable<T>` → `Comparable`; `T extends Number & Comparable<T>` → `Number`).
* Casts are inserted where values come out (`String s = box.get()` → `String s = (String) box.get()`).
* **Bridge methods** are generated to keep polymorphism working after erasure.

```java
class StringBox implements Comparable<StringBox> {
    public int compareTo(StringBox o) { … }
    // javac also generates:  public synthetic bridge int compareTo(Object o) { return compareTo((StringBox) o); }
}
```

**Consequences of erasure (the "you can't" list):**

| Can't | Why | Workaround |
|---|---|---|
| `new T()` | the type is unknown at run time | pass a `Supplier<T>` or `Class<T>` |
| `new T[10]`, `new List<String>[10]` | arrays need a reifiable component type | `(T[]) new Object[n]` (unchecked), `Array.newInstance(cls, n)`, or a `List` |
| `obj instanceof List<String>` | no type info at run time | `instanceof List<?>` (and `instanceof List<String> l` is allowed only when the compiler can prove it's safe) |
| `List<int>` | type arguments must be reference types | `List<Integer>`, or primitive collections (Valhalla will change this) |
| static field of type `T` | one static per class, shared by all parameterisations | — |
| overload `m(List<String>)` and `m(List<Integer>)` | same erasure → name clash | different method names |
| catch `T` or a generic exception class | exception handling is a run-time check | — |
| `List<String>.class` | there's only `List.class` | type tokens: `new TypeReference<List<String>>(){}` (super type tokens via `getGenericSuperclass()`) |

Erasure was chosen for **migration compatibility**: generic code interoperates with pre-Java-5 raw code and old class files.

What is **not** erased: generic signatures in class files (the `Signature` attribute) for fields, methods and supertypes. That's why reflection can read `Field.getGenericType()` → `List<String>`, and why Jackson and Gson's super type tokens work. Only the types of *local objects at run time* are lost.

## 4. Invariance, and why arrays are different
```java
List<Integer> ints = new ArrayList<>();
List<Number> nums = ints;          // ✘ compile error: List<Integer> is NOT a List<Number>
nums.add(3.14);                    // (otherwise this would corrupt ints)

Integer[] intArr = new Integer[1];
Number[] numArr = intArr;          // ✔ arrays are covariant…
numArr[0] = 3.14;                  // …so this compiles and throws ArrayStoreException at run time
```

## 5. Wildcards and PECS
| Wildcard | Read as | You can GET | You can PUT |
|---|---|---|---|
| `List<?>` | list of some unknown type | `Object` | only `null` |
| `List<? extends Number>` | a list of Number or a subtype | `Number` | only `null` → a **producer** |
| `List<? super Integer>` | a list of Integer or a supertype | `Object` | `Integer` (and subtypes) → a **consumer** |

**PECS: Producer Extends, Consumer Super** (Effective Java item 31).
```java
public static <T> void copy(List<? super T> dest, List<? extends T> src) {   // java.util.Collections.copy
    for (T t : src) dest.add(t);
}
static double sum(Collection<? extends Number> c) { … }           // reads Numbers
static void fill(List<? super Integer> l) { l.add(1); }          // writes Integers
static <T extends Comparable<? super T>> void sort(List<T> l)    // T may inherit compareTo from a superclass
```
`Comparable<? super T>` lets `sort` work for `java.sql.Timestamp`, whose `compareTo` is inherited from `Date implements Comparable<Date>`.

**Wildcard capture**: `List<?>` can't call `set(i, list.get(j))` because the two `?` might differ. A private generic helper `<T> void swapHelper(List<T> l, …)` "captures" the wildcard.

## 6. Bounded type parameters
```java
<T extends Number> double avg(List<T> l)                 // upper bound
<T extends Number & Comparable<T>> T clampMax(T a, T b)   // multiple bounds: class first, then interfaces
class Node<T extends Comparable<T>>                       // recursive bound
abstract class Builder<T extends Builder<T>> { T self() } // "curiously recurring" pattern for fluent builders
enum E extends Enum<E>                                    // the JDK's own recursive bound
```
There's no lower bound on a type *parameter* (`<T super X>` doesn't exist); only wildcards have `super`.

## 7. Raw types and heap pollution
```java
List raw = new ArrayList<String>();
raw.add(42);                       // unchecked warning; compiles
List<String> strings = raw;        // unchecked warning
String s = strings.get(0);         // ClassCastException HERE, far from the bug
```
**Heap pollution**: a variable of a parameterised type refers to an object that isn't of that type. Sources: raw types, unchecked casts, and **generic varargs** (a `T...` parameter is really a `T[]` array, created with the erased type). Mark safe varargs methods with `@SafeVarargs` (allowed on static, final and private methods, and constructors) only if the method doesn't store into or expose the array.

## 8. Type inference
* Diamond: `Map<String, List<Integer>> m = new HashMap<>();`
* Target typing: `List<String> l = Collections.emptyList();` (T inferred from the assignment target).
* Generalised target typing (Java 8) works through method arguments: `foo(Collections.emptyList())`.
* `var` + diamond infers `Object`: `var list = new ArrayList<>();` → `ArrayList<Object>`.
* When inference fails in chains (`Comparator.comparing(p -> p.name()).reversed()` → `p` is `Object`), add an explicit type: `Comparator.comparing((Person p) -> p.name()).reversed()` or `Comparator.<Person, String>comparing(...)`.

## 9. Generic singleton factory, type-safe heterogeneous container
```java
// one instance serves every T (safe because it holds no T)
private static final UnaryOperator<Object> IDENTITY = t -> t;
@SuppressWarnings("unchecked") static <T> UnaryOperator<T> identity() { return (UnaryOperator<T>) IDENTITY; }

// Effective Java item 33: keys are Class<T> objects
class Favorites {
    private final Map<Class<?>, Object> map = new HashMap<>();
    <T> void put(Class<T> type, T value) { map.put(Objects.requireNonNull(type), type.cast(value)); }
    <T> T get(Class<T> type) { return type.cast(map.get(type)); }
}
```

## 10. Interview questions
1. **What is type erasure?** Generic types are checked at compile time and removed from bytecode (replaced by bounds plus casts); bridge methods preserve polymorphism.
2. **Is `List<Object>` a supertype of `List<String>`?** No (invariance). `List<?>` and `List<? extends Object>` are.
3. **Difference between `List<?>`, `List<Object>` and raw `List`?** `List<?>`: some unknown type, read-only (except null), type-safe. `List<Object>`: accepts anything, but `List<String>` isn't assignable to it. Raw: opts out of type checking entirely.
4. **Explain PECS with an example.** `Collections.copy(List<? super T> dest, List<? extends T> src)`.
5. **Why can't you create a generic array?** Arrays check element types at run time; with erasure the JVM couldn't enforce `T[]`, so the array would be unsafe.
6. **How does Jackson get `List<String>` at run time if generics are erased?** From the generic *signature* stored in class files: an anonymous subclass `new TypeReference<List<String>>(){}` records its superclass's type argument, readable via `getGenericSuperclass()`.
7. **What's a bridge method?** A synthetic method javac generates (for generic overriding or covariant returns) that casts and delegates.
8. **Can a static method use the class's type parameter?** No; it must declare its own: `static <T> Box<T> of(T v)`.

▶ Run: [`GenericsDemo`](../src/main/java/com/javaprep/generics/GenericsDemo.java) · [`TypeSafeContainers`](../src/main/java/com/javaprep/generics/TypeSafeContainers.java)

➡️ Next module: [08 — Enums, Annotations, Reflection](../../08-enums-annotations-reflection/notes/13-Enums.md)

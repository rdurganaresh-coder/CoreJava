# 07 — Interfaces, Default Methods, Abstract Classes, Sealed Types

## 1. What an interface can contain (by version)

| Member | Since | Implicit modifiers |
|---|---|---|
| abstract methods | 1.0 | `public abstract` |
| constants | 1.0 | `public static final` (must be initialised) |
| nested types | 1.1 | `public static` |
| **default methods** | 8 | `public` (has a body) |
| **static methods** | 8 | `public` unless `private`; **not inherited** by implementing classes (call `Iface.m()`) |
| **private methods** (instance and static) | 9 | helpers for default/static methods |
| `sealed` / `non-sealed` | 17 | restrict implementors |

No instance fields, no constructors, no instance initialisers. Interfaces can extend **multiple** interfaces.

```java
public interface Shape extends Comparable<Shape> {
    double PI_ISH = 3.14;                       // public static final
    double area();                              // public abstract
    default String describe() { return name() + " area " + fmt(area()); }   // default
    static Shape unit() { return () -> 1.0; }   // static factory
    private String fmt(double d) { return String.format("%.2f", d); }       // private helper (9)
    private String name() { return getClass().getSimpleName(); }
    @Override default int compareTo(Shape o) { return Double.compare(area(), o.area()); }
}
```

## 2. Why default methods exist
To **evolve interfaces without breaking implementations**. Java 8 added `forEach`, `stream`, `removeIf` and `spliterator` to `Collection` and `Iterable`; without defaults, every third-party `Collection` implementation would have stopped compiling.

## 3. The diamond problem and resolution rules
```java
interface A { default String hi() { return "A"; } }
interface B extends A { default String hi() { return "B"; } }
interface C extends A { default String hi() { return "C"; } }
class D implements B, C { }                     // ✘ compile error: D inherits unrelated defaults
class E implements B, C {
    @Override public String hi() { return B.super.hi() + C.super.hi(); }   // ✔ must override; pick with X.super
}
```
**Three rules (in order):**
1. **Classes win.** A method from the superclass chain (even an abstract one) beats any default method.
2. **More specific interface wins.** If `B extends A`, B's default beats A's.
3. Otherwise the class **must override** (and may call `X.super.m()`).

There's no state diamond, since interfaces have no instance fields.

Also: a default method **can't** override `equals`, `hashCode` or `toString` from `Object` (compile error), because rule 1 would make it useless anyway.

## 4. Abstract class vs interface

| | Abstract class | Interface |
|---|---|---|
| Instance state | ✔ fields | ✘ (constants only) |
| Constructors | ✔ | ✘ |
| Multiple inheritance | ✘ (one superclass) | ✔ (many interfaces) |
| Method access | any | public (private helpers since 9) |
| Purpose | shared **implementation** + state for closely related classes ("is-a") | a **capability/contract** across unrelated classes ("can-do": `Comparable`, `Runnable`, `AutoCloseable`) |
| Evolution | add concrete methods freely | add default methods |
| Lambda target | ✘ | ✔ if functional (one abstract method) |

**Common design**: an interface for the type, plus an abstract *skeletal implementation* (`List` + `AbstractList`, `Map` + `AbstractMap`). Callers depend on the interface; implementors extend the skeleton.

## 5. Functional interfaces
Exactly **one abstract method** (SAM). Methods inherited from `Object` (like `equals`) don't count; defaults and statics don't count. `@FunctionalInterface` makes the compiler check it. Examples: `Runnable`, `Callable`, `Comparator` (it declares `equals`, which doesn't count), `Function`, `Predicate`. See chapter 15.

## 6. Marker interfaces
No methods; they tag a type: `Serializable`, `Cloneable`, `RandomAccess`, `Remote`. Compared to annotations: a marker interface defines a **type** (it can be checked at compile time: `void write(Serializable s)`); an annotation can carry data and be applied to methods and fields. `Cloneable` is a famous design mistake: it changes the behaviour of a protected method in `Object` instead of declaring `clone()`.

## 7. Sealed classes and interfaces (JDK 17, JEP 409)
```java
public sealed interface Shape permits Circle, Square, Polygon { }
public record Circle(double r) implements Shape { }            // records are implicitly final
public final class Square implements Shape { … }
public non-sealed class Polygon implements Shape { … }         // re-opens the hierarchy below this point
```
* Every permitted subclass must be `final`, `sealed` or `non-sealed`, must directly extend the sealed type, and must be in the same module (or the same package in an unnamed module).
* `permits` may be omitted if the subclasses are in the same file.
* Benefits: **exhaustive pattern switches** without `default` (chapter 18), a domain modelled as a closed set of alternatives (algebraic data types: "a Shape is a Circle OR a Square").
* Reflection: `Class.isSealed()`, `getPermittedSubclasses()`.

## 8. Static and default method subtleties
* `Iface.staticMethod()` only; `implObj.staticMethod()` and `SubIface.staticMethod()` don't compile (static interface methods aren't inherited, unlike class statics).
* A class implementing two interfaces with the same **abstract** method signature implements it once (fine). Same signature but different return types that aren't covariant → compile error.
* Constant interface **anti-pattern**: implementing an interface just to get its constants pollutes the class's API. Use a final class with a private constructor, or an enum.

## 9. Interview questions
1. **Can an interface have a constructor?** No. **An abstract class?** Yes, called by subclass constructors.
2. **Can an interface extend a class?** No; it can extend only interfaces.
3. **Why can't default methods override `equals`/`hashCode`?** "Class wins" means `Object`'s version would always be used: such a default would be dead code, so it's forbidden.
4. **Can you instantiate an interface?** Not directly; an anonymous class or a lambda creates an implementation.
5. **When would you pick an abstract class over an interface in Java 8+?** When you need instance state, constructors, non-public members or protected hooks, or to control the construction sequence.
6. **Two interfaces with the same default method?** You must override it; you may delegate with `A.super.m()`.

▶ Run: [`src/demos/InterfacesDemo.java`](../src/main/java/com/javaprep/oop/InterfacesDemo.java)

➡️ Next: [08 — The Object Class: equals, hashCode, toString, clone](08-Object-Class-Methods.md)

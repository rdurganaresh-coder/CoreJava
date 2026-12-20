# 05 — OOP Foundations: Classes, Objects, Constructors, Initialisation, Access Control

## 1. The four pillars (and what they really mean in Java)

| Pillar | Meaning | Java mechanism |
|---|---|---|
| **Encapsulation** | hide state, expose behaviour; keep invariants inside | `private` fields, methods that validate, immutability |
| **Abstraction** | expose *what*, hide *how* | interfaces, abstract classes, public API vs implementation |
| **Inheritance** | reuse and specialise ("is-a") | `extends`, `implements` |
| **Polymorphism** | one interface, many implementations | overriding + dynamic dispatch (run time); overloading (compile time) |

Plus: **composition** ("has-a"), usually preferred over inheritance (Effective Java item 18).

## 2. Anatomy of a class

```java
package com.shop;                         // namespace + access boundary
import java.util.List;

public class Order implements Comparable<Order> {   // top-level class: public or package-private only
    // fields
    private static int created;            // one per class
    private final long id;                 // one per object; final ⇒ must be assigned exactly once
    private List<String> items = new ArrayList<>();   // instance initialiser expression

    static { /* static initialiser: runs once, at class initialisation */ }
    { /* instance initialiser: runs before every constructor body, after super() */ }

    public Order(long id) { this.id = id; created++; }          // constructor
    public Order() { this(System.nanoTime()); }                 // constructor chaining with this(...)

    public long id() { return id; }                             // instance method
    public static int created() { return created; }             // static method
    @Override public int compareTo(Order o) { return Long.compare(id, o.id); }

    class Line { }                 // inner class
    static class Builder { }       // static nested class
}
```

One public top-level class per file, and the file name must match it.

## 3. Constructors
* Same name as the class, no return type (`void Order()` is a *method*, a classic trap).
* If you write **no** constructor, javac adds a **default** no-arg constructor with the class's access level. If you write any constructor, no default is added.
* The first statement is `this(...)` or `super(...)`; if neither is written, javac inserts `super()`. If the parent has no no-arg constructor, that's a compile error.
* **Flexible constructor bodies** (final in JDK 25, JEP 513): statements may appear *before* `super(...)` / `this(...)` as long as they don't touch `this` (they can validate arguments and assign fields of the object being constructed, which fixes the "superclass constructor calls an overridden method that sees uninitialised fields" problem):
  ```java
  public PositiveBox(int v) {
      if (v <= 0) throw new IllegalArgumentException();   // before super(): allowed since JDK 25
      super(v);
  }
  ```
* Constructors are not inherited and not members; they can't be `static`, `final`, `abstract` or `synchronized`.
* A `private` constructor prevents instantiation from outside (singletons, utility classes, factories).
* Copy constructor: `public Order(Order other)`, which is preferred over `clone()`.

## 4. Object creation and initialisation order (memorise this)

```
new Child()
  1. Class loading/initialisation if not done yet:
       Parent static fields & static blocks (textual order)
       Child  static fields & static blocks (textual order)
  2. Memory allocated; ALL fields set to default values (0, null, false)
  3. Child constructor called → first line super(...)
       3a. Parent: Object() → Parent instance field initialisers & instance blocks (textual order) → Parent constructor body
       3b. Child instance field initialisers & instance blocks (textual order)
       3c. Child constructor body
  4. Reference returned
```

**Trap: overridable method called from a superclass constructor**
```java
class Parent { Parent() { show(); } void show() { System.out.println("parent"); } }
class Child extends Parent {
    private String name = "child";
    @Override void show() { System.out.println("name = " + name); }
}
new Child();   // prints "name = null": Child.show runs before Child's field initialisers
```
Rule: never call overridable methods from constructors.

**Static initialisation is lazy and happens once.** A class is initialised on first: `new`, a static method call, a non-constant static field access, `Class.forName(name)`, subclass initialisation, or reflection. **Not** on: accessing a compile-time constant (`static final int X = 5` is inlined), `Foo.class`, declaring a variable or array of the type (`new Foo[10]`). See [`src/demos/OopInitOrderDemo.java`](../src/main/java/com/javaprep/oop/OopInitOrderDemo.java).

## 5. `this` and `super`
* `this`: the current object; disambiguates fields from parameters; passes the current object; `this(...)` chains constructors; returns `this` for fluent APIs.
* `super`: accesses parent members (`super.method()`, `super.field`), `super(...)` calls the parent constructor. `super.super` doesn't exist.
* `Outer.this` from an inner class; `Interface.super.method()` to call a specific default method.

## 6. Static members
* Belong to the class; shared by all instances; accessible without an object.
* A static method can't use `this` or call instance members directly (there's no object).
* Static methods are **hidden, not overridden**: the call is resolved by the *compile-time* type.
  ```java
  Parent p = new Child(); p.staticMethod();   // calls Parent.staticMethod
  ```
* `((Foo) null).staticMethod()` works: no NPE, because no object is needed.
* Static nested classes, `static import`, static blocks.

## 7. Access modifiers

| Modifier | Same class | Same package | Subclass (other package) | Everywhere |
|---|---|---|---|---|
| `private` | ✔ | | | |
| *(package-private)* | ✔ | ✔ | | |
| `protected` | ✔ | ✔ | ✔ (through inheritance) | |
| `public` | ✔ | ✔ | ✔ | ✔ (and, with modules, only if the package is **exported**) |

**`protected` subtlety:** in another package, a subclass can access a protected member only through a reference of **its own type** (or a subtype), not through a `Parent` reference:
```java
package b; class Child extends a.Parent {
    void f(a.Parent p, Child c) { /* p.prot(); ✘ compile error */ c.prot(); /* ✔ */ prot(); /* ✔ */ }
}
```
`private` is per **class**, not per object: one instance can read another instance's private fields (that's how `equals` works). Since JDK 11 (**nestmates**, JEP 181), nested classes access each other's privates directly, without synthetic `access$000` bridge methods.

Other modifiers: `final`, `abstract`, `static`, `synchronized`, `native`, `transient`, `volatile`, `strictfp` (obsolete), `sealed`/`non-sealed` (JDK 17), `default` (interface methods).

## 8. Encapsulation done right
```java
public final class Account {
    private final String id;
    private long balanceCents;                       // invariant: never negative
    private final List<String> history = new ArrayList<>();

    public void withdraw(long cents) {
        if (cents <= 0 || cents > balanceCents) throw new IllegalArgumentException("bad amount");
        balanceCents -= cents;
        history.add("withdraw " + cents);
    }
    public List<String> history() { return List.copyOf(history); }   // never leak the mutable internals
}
```
Getters and setters for every field are *not* encapsulation: expose operations that keep invariants. Defensive copies on the way **in** (constructor parameters) and **out** (getters).

## 9. Immutable class recipe
1. Make the class `final` (or give it a private constructor with factories).
2. Make all fields `private final`.
3. No setters or mutators.
4. Defensive-copy mutable inputs in the constructor (`List.copyOf`, `new Date(d.getTime())`).
5. Return copies or unmodifiable views of mutable fields.
6. Don't let `this` escape during construction.

Or just use a `record` (chapter 18) with defensive copies in its compact constructor. Benefits: thread-safe, safe hash keys, cacheable, failure atomicity. Examples: `String`, wrappers, `BigDecimal`, `java.time.*`, `List.of`. See [`src/solutions/ImmutableClassDesign.java`](../src/main/java/com/javaprep/oop/ImmutableClassDesign.java).

## 10. Coupling and cohesion, SOLID in one table
| Principle | Meaning | Java smell when violated |
|---|---|---|
| **S**ingle responsibility | one reason to change | `OrderService` that also formats PDFs and sends email |
| **O**pen/closed | extend without modifying | a growing `switch (type)` → use polymorphism or sealed types + pattern switch |
| **L**iskov substitution | subtypes honour the parent's contract | `Square extends Rectangle` breaking `setWidth`; `UnsupportedOperationException` overrides |
| **I**nterface segregation | small, focused interfaces | a fat `Worker` interface with `eat()` for robots |
| **D**ependency inversion | depend on abstractions; inject them | `new MySqlRepo()` inside business logic |

## 11. Interview questions
1. **Can a constructor be private? final? static?** Private yes; final/static no.
2. **Can you call a constructor from a method?** Only via `new`; `this(...)` only as a constructor's first statement (or after JDK 25's prologue statements).
3. **What's the order of initialisation for static and instance blocks with inheritance?** See section 4: parent static, child static, parent instance + constructor, child instance + constructor.
4. **Does a class with only static methods need a private constructor?** Yes, to prevent instantiation (and make it `final`).
5. **Is Java 100% object-oriented?** No: primitives and static members aren't objects (Project Valhalla's value classes narrow the gap).
6. **What happens if a constructor throws?** The object is never returned; but if `this` escaped (registered in a static list, say), a partially constructed object is visible. Finalizer attacks exploited this, which is why security-sensitive classes are `final` or check in a static factory.

▶ Run: [`src/demos/OopInitOrderDemo.java`](../src/main/java/com/javaprep/oop/OopInitOrderDemo.java)

➡️ Next: [06 — Inheritance & Polymorphism](06-Inheritance-Polymorphism.md)

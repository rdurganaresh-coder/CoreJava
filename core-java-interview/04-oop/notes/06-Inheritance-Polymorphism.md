# 06 — Inheritance, Overloading, Overriding and Dynamic Dispatch

## 1. Inheritance basics
* `class B extends A`: **single** inheritance of classes; every class ultimately extends `Object`.
* Inherited: public and protected members, plus package-private ones if in the same package. **Not** inherited: constructors, private members (they exist in the object but aren't accessible), static members (accessible through the subclass but hidden, not overridden).
* `final class` → can't be extended (String, Integer, records). `final` method → can't be overridden.
* `sealed class Shape permits Circle, Square` (JDK 17): controlled extension.

## 2. Overloading (compile-time polymorphism)
Same name, **different parameter lists** (number, types, order). The return type alone doesn't count; neither do parameter names or `throws` clauses.

**How javac picks the overload (JLS 15.12.2), in three phases:**
1. **Exact match or widening only**: no boxing, no varargs.
2. **Boxing/unboxing allowed**: still no varargs.
3. **Varargs allowed**.

Within a phase, the **most specific** method wins; if none is more specific, the call is ambiguous (compile error).

```java
void m(long x)    { System.out.println("long"); }
void m(Integer x) { System.out.println("Integer"); }
void m(int... x)  { System.out.println("varargs"); }
m(5);              // "long": widening (phase 1) beats boxing (phase 2) beats varargs (phase 3)

void n(Object o) { System.out.println("Object"); }
void n(String s) { System.out.println("String"); }
n(null);           // "String": more specific
// add n(Integer i) → n(null) is ambiguous: compile error

void p(Object o)  { System.out.println("Object"); }
void p(int... a)  { System.out.println("int..."); }
p(5);              // "Object": boxing to Integer (phase 2) beats varargs (phase 3)

void q(long a, int b) {}  void q(int a, long b) {}
q(1, 1);           // ambiguous
```

**Overloading is resolved on the static (declared) type of arguments**, not their run-time type:
```java
void print(Object o) { System.out.println("object"); }
void print(String s) { System.out.println("string"); }
Object o = "hello";
print(o);          // "object": overload chosen at compile time
```
This is why the Visitor pattern needs double dispatch, and why `List.remove(int index)` vs `remove(Object o)` bites: `list.remove(1)` removes **index** 1; `list.remove(Integer.valueOf(1))` removes the **value**.

## 3. Overriding (run-time polymorphism)
Rules for a method in a subclass to override one in the superclass:

| Rule | Detail |
|---|---|
| Signature | same name and parameter types (after erasure) |
| Return type | same, or a **subtype** (covariant return, Java 5) for references; identical for primitives |
| Access | same or **wider** (`protected` → `public` OK; `public` → `protected` ✘) |
| Checked exceptions | same, narrower, fewer or none; never new or broader checked exceptions (unchecked are free) |
| Can't override | `final`, `static` (that's hiding), `private` (not visible: a same-named method is a new method) |
| `@Override` | optional but **always use it**: the compiler catches typos and signature mismatches |

```java
class Animal { protected Animal create() throws IOException { … } }
class Dog extends Animal {
    @Override public Dog create() throws FileNotFoundException { … }   // ✔ wider access, covariant return, narrower exception
}
```

Covariant returns are implemented by a **bridge method**: javac generates a synthetic `Animal create()` in `Dog` that calls `Dog create()`.

### Fields are NOT polymorphic
```java
class A { String name = "A"; String name() { return name; } }
class B extends A { String name = "B"; @Override String name() { return name; } }
A a = new B();
a.name;     // "A": field access uses the static type (field hiding)
a.name();   // "B": method call uses the run-time type
```

### Static methods are NOT polymorphic
```java
class A { static String who() { return "A"; } }
class B extends A { static String who() { return "B"; } }
A ab = new B(); ab.who();   // "A"
```

## 4. How dynamic dispatch works: vtables and itables

```
Class A  vtable              Class B extends A  vtable (inherits A's layout, overrides slots)
┌───┬────────────────┐       ┌───┬────────────────┐
│ 0 │ Object.hashCode│       │ 0 │ Object.hashCode│
│ 1 │ Object.equals  │       │ 1 │ Object.equals  │
│ 2 │ A.speak        │  ──►  │ 2 │ B.speak  ◄── overridden: same slot, new pointer
│ 3 │ A.walk         │       │ 3 │ A.walk          │
└───┴────────────────┘       │ 4 │ B.fetch  ◄── new method appended
                             └───┴────────────────┘
invokevirtual A.speak  →  obj.klass.vtable[2]   (one indexed load: fast)
invokeinterface        →  search the itable for the interface, then index (a bit slower)
```

The JIT usually removes even that: with **class hierarchy analysis** (only one implementation loaded) or **inline caches** (the call site has only seen `B` → a direct, inlinable call guarded by a type check). Monomorphic and bimorphic sites are cheap; *megamorphic* sites (3+ receiver types) fall back to a vtable/itable call and block inlining.

## 5. Upcasting, downcasting, `instanceof`
```java
Animal a = new Dog();           // upcast: implicit, always safe
Dog d = (Dog) a;                // downcast: explicit; ClassCastException if a isn't a Dog
if (a instanceof Dog dog) {     // pattern matching (JDK 16): test + cast + bind
    dog.fetch();
}
```
Casting between unrelated classes (`(String) new Integer(1)`) is a compile error; casting to an interface usually compiles (a subclass might implement it) unless the class is final.

## 6. Abstract classes
```java
public abstract class Shape {
    private final String name;
    protected Shape(String name) { this.name = name; }   // abstract classes HAVE constructors
    public abstract double area();                       // no body; subclasses must implement
    public String describe() { return name + " area=" + area(); }   // template method
}
```
* Can't be instantiated (but an anonymous subclass can: `new Shape("x") { double area() { return 0; } }`).
* May have zero abstract methods (just to prevent instantiation, like `HttpServlet`).
* `abstract` can't be combined with `final`, `private` or `static` on a method.
* A concrete subclass must implement all abstract methods, or be abstract itself.

## 7. Composition over inheritance
**Fragile base class** example (Effective Java item 18):
```java
class CountingSet<E> extends HashSet<E> {
    int added = 0;
    @Override public boolean add(E e) { added++; return super.add(e); }
    @Override public boolean addAll(Collection<? extends E> c) { added += c.size(); return super.addAll(c); }
}
s.addAll(List.of("a", "b", "c"));   // added == 6, not 3: HashSet.addAll calls add() internally (self-use)
```
Fix: **forwarding/decorator** — wrap a `Set` and delegate. Inheritance breaks encapsulation (the subclass depends on the parent's implementation details). Use inheritance for real is-a relationships designed for extension ("design and document for inheritance or else prohibit it").

## 8. The Liskov Substitution Principle, concretely
A subclass must not: strengthen preconditions (accept less), weaken postconditions (promise less), throw new exceptions, or break invariants. Classic violations: `Square extends Rectangle` with independent setters, a read-only list whose `add` throws `UnsupportedOperationException` (accepted in the JDK as "optional operations", but it's a design trade-off).

## 9. Interview questions
1. **Can you override a private or static method?** No. Private methods aren't visible (a new method); static methods are hidden.
2. **Can you overload `main`?** Yes; the JVM calls only the `public static void main(String[])` (or, since JDK 25, instance/no-arg `main` variants with a defined priority).
3. **Can an overriding method throw a checked exception the parent didn't declare?** No (it may throw unchecked ones).
4. **What is a covariant return type and how is it implemented?** Returning a subtype; through a synthetic bridge method.
5. **Why does `a.field` use the declared type but `a.method()` the actual type?** Fields are resolved statically (no vtable for fields); instance methods are dispatched dynamically.
6. **Output?** `class A { void f(Object o){print("A.obj");} } class B extends A { void f(String s){print("B.str");} }` with `A x = new B(); x.f("hi");` prints **`A.obj`**: `B.f(String)` is an overload, not an override, and the compile-time type `A` only has `f(Object)`.

▶ Run: [`src/demos/PolymorphismDemo.java`](../src/main/java/com/javaprep/oop/PolymorphismDemo.java)

➡️ Next: [07 — Interfaces & Abstract Classes](07-Interfaces-Abstract-Classes.md)

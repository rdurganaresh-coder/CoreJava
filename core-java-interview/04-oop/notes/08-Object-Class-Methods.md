# 08 — The `Object` Class: equals, hashCode, toString, clone, getClass, finalize

```java
public class Object {
    public Object()
    public final native Class<?> getClass();
    public native int hashCode();
    public boolean equals(Object obj)              { return this == obj; }
    protected native Object clone() throws CloneNotSupportedException;
    public String toString()                       { return getClass().getName() + "@" + Integer.toHexString(hashCode()); }
    public final native void notify();
    public final native void notifyAll();
    public final void wait() throws InterruptedException
    public final void wait(long timeoutMillis) throws InterruptedException
    public final void wait(long timeoutMillis, int nanos) throws InterruptedException
    @Deprecated(since="9", forRemoval=true) protected void finalize() throws Throwable { }
}
```
`wait`/`notify` are covered in the concurrency pack. Here: the rest.

## 1. `equals` — the contract (from the Javadoc)
For non-null references x, y, z:
1. **Reflexive**: `x.equals(x)` is true.
2. **Symmetric**: `x.equals(y)` ⇔ `y.equals(x)`.
3. **Transitive**: `x.equals(y)` and `y.equals(z)` ⇒ `x.equals(z)`.
4. **Consistent**: repeated calls give the same result if nothing used in the comparison changes.
5. **Non-null**: `x.equals(null)` is false (never throws).

### A correct implementation
```java
public final class Point {
    private final int x, y;
    @Override public boolean equals(Object o) {
        if (this == o) return true;                       // fast path
        if (!(o instanceof Point p)) return false;        // handles null; pattern binding
        return x == p.x && y == p.y;                      // compare significant fields
    }
    @Override public int hashCode() { return 31 * Integer.hashCode(x) + Integer.hashCode(y); }   // or Objects.hash(x, y)
    @Override public String toString() { return "Point[x=" + x + ", y=" + y + "]"; }
}
```
Field comparisons: primitives with `==` (but `Float.compare` / `Double.compare` for floating point, because of NaN and −0.0), objects with `Objects.equals(a, b)` (null-safe), arrays with `Arrays.equals`.

### `instanceof` vs `getClass()` in equals
| | `instanceof` | `getClass() != o.getClass()` |
|---|---|---|
| Subclass instances can be equal to parent instances | yes | no |
| Liskov-friendly (a subclass usable where the parent is expected) | ✔ | ✘ |
| Symmetry risk | **yes**, if a subclass adds a field and overrides equals | no |

**The unsolvable problem** (Effective Java item 10): *there is no way to extend an instantiable class and add a value component while preserving the equals contract.* `ColorPoint extends Point` with a color: comparing ignoring color breaks transitivity; comparing with color breaks symmetry. Solutions: make value classes `final` (or records), or use **composition** (`ColorPoint` *has* a `Point`).

### Classic equals mistakes
* Overloading instead of overriding: `public boolean equals(Point p)` → collections call `equals(Object)` and never see it. `@Override` catches this.
* Overriding `equals` without `hashCode` (see below).
* Using mutable fields in equals/hashCode for objects stored in hash collections.
* Comparing doubles with `==`.

## 2. `hashCode` — the contract
1. Consistent across calls while the fields used by equals don't change (it *may* differ between JVM runs).
2. **Equal objects must have equal hash codes.**
3. Unequal objects *may* collide (but fewer collisions → faster hash tables).

**What breaks if you override equals but not hashCode:**
```java
Set<Point> set = new HashSet<>();
set.add(new Point(1, 2));
set.contains(new Point(1, 2));   // false (almost always): the identity hash codes differ → different bucket
```

**The mutable key bug:**
```java
List<Integer> key = new ArrayList<>(List.of(1)); map.put(key, "v");
key.add(2);                       // hashCode changes
map.get(key);                     // null: looked up in the wrong bucket; the entry is "lost" (a leak)
```

**Recipe:** `result = 31 * result + fieldHash` for each significant field; `Objects.hash(a, b, c)` is convenient but allocates a varargs array and boxes primitives; records generate it for you. Cache the hash for immutable objects if it's expensive (as `String` does).

**Identity hash code**: `Object.hashCode()` isn't the address. HotSpot generates a random number (thread-local xorshift, `-XX:hashCode=5`) on first call and stores it in the object's **mark word**. `System.identityHashCode(o)` gets it even when hashCode is overridden. Calling it on an object forces lock inflation if the object is lightweight-locked (the mark word is busy).

## 3. `toString`
* Default: `com.x.Point@1b6d3586` (class name + hex identity hash).
* Override for every value class: it's called implicitly by string concatenation, `println`, debuggers and loggers.
* Don't include sensitive data (passwords, tokens); beware of cycles (A prints B prints A → `StackOverflowError`, as with bidirectional JPA relationships).
* `Objects.toString(o, "default")`, `String.valueOf(o)` (null-safe).

## 4. `clone` and why it's broken
```java
class Sheep implements Cloneable {
    String name; List<String> tags = new ArrayList<>();
    @Override public Sheep clone() {
        try {
            Sheep copy = (Sheep) super.clone();      // field-by-field SHALLOW copy, no constructor runs
            copy.tags = new ArrayList<>(tags);       // deep-copy mutable fields yourself
            return copy;
        } catch (CloneNotSupportedException e) { throw new AssertionError(e); }
    }
}
```
* `Object.clone()` throws `CloneNotSupportedException` unless the class implements `Cloneable` (a marker interface that changes a protected method's behaviour).
* It's **shallow**: references are copied, so referenced objects are shared.
* No constructor is called; `final` fields can't be reassigned in `clone()` (so deep copies of final fields are impossible).
* Arrays have a public `clone()` that works well (shallow for object arrays).

| Copy technique | Depth | Notes |
|---|---|---|
| `clone()` | shallow unless you fix fields | avoid for new code |
| **Copy constructor / static factory** | you decide | ✔ preferred: `new ArrayList<>(other)`, `Order.copyOf(o)` |
| Serialization round-trip | deep | slow, needs Serializable, security concerns |
| JSON/mapper libraries | deep | convenient, slower |
| Immutable objects | no copy needed | ✔ best |

See [`src/solutions/DeepCopyStrategies.java`](../src/main/java/com/javaprep/oop/DeepCopyStrategies.java).

## 5. `getClass()` vs `.class` vs `instanceof`
* `obj.getClass()` returns the **run-time** class; its declared return type is `Class<? extends |T|>`.
* `Foo.class` is a class literal (doesn't trigger initialisation).
* For arrays: `new int[0].getClass().getName()` is `[I`, `String[].class.getName()` is `[Ljava.lang.String;`.
* Anonymous classes: `Outer$1`; lambdas: `Outer$$Lambda/0x…` (hidden classes, JDK 15).

## 6. `finalize` — deprecated for removal
`finalize()` was called (maybe) by a finaliser thread before GC reclaimed the object. Problems: **no guarantee** it runs, unpredictable timing, it delays reclamation by at least one more GC cycle, it can resurrect objects, exceptions in it are ignored, it enables finaliser attacks, and it hurts performance. Deprecated in JDK 9, **deprecated for removal** in JDK 18 (JEP 421; `--finalization=disabled` to test).
Replacements: **try-with-resources** (`AutoCloseable`) for deterministic cleanup, and `java.lang.ref.Cleaner` (JDK 9) as a safety net (chapter 22).

## 7. Related helpers in `java.util.Objects`
`equals(a, b)`, `deepEquals`, `hash(values…)`, `hashCode(o)` (0 for null), `toString(o[, nullDefault])`, `requireNonNull(o[, msg | supplier])`, `requireNonNullElse(o, def)`, `requireNonNullElseGet`, `isNull`, `nonNull`, `compare(a, b, comparator)`, `checkIndex(i, len)`, `checkFromToIndex`, `checkFromIndexSize`, `toIdentityString(o)` (JDK 19).

## 8. Interview questions
1. **If two objects are equal, must their hash codes be equal? And the reverse?** Yes; no (collisions are allowed).
2. **What happens if hashCode always returns 42?** Correct but slow: every key lands in one bucket (in `HashMap` the bucket becomes a red-black tree after 8 entries if keys are Comparable, so O(log n) instead of O(n)).
3. **Why should equals use `instanceof` with records/final classes but be careful with inheritance?** Symmetry and transitivity break when subclasses add state.
4. **Shallow vs deep copy?** A shallow copy shares referenced objects; a deep copy duplicates the whole object graph.
5. **Why is `Cloneable` considered broken?** It has no `clone` method; it alters `Object.clone`'s behaviour; clone bypasses constructors, conflicts with final fields, and throws a checked exception.
6. **Can equals throw an exception?** It shouldn't: return false for null or a different type. `ClassCastException` from a careless cast is a bug.
7. **Is `hashCode` the memory address?** No (by default it's a random-ish number stored in the header; objects move during GC anyway).

▶ Run: [`src/demos/ObjectMethodsDemo.java`](../src/main/java/com/javaprep/oop/ObjectMethodsDemo.java) · [`src/solutions/EqualsHashCodeContract.java`](../src/main/java/com/javaprep/oop/EqualsHashCodeContract.java)

➡️ Next: [09 — Nested, Inner, Local & Anonymous Classes](09-Nested-Inner-Anonymous-Classes.md)

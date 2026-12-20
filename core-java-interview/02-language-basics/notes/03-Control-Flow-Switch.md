# 03 — Control Flow, Loops and the Evolution of `switch`

## 1. Conditionals and loops

```java
if (x > 0) { … } else if (x < 0) { … } else { … }
while (cond) { … }            // may run 0 times
do { … } while (cond);        // runs at least once
for (int i = 0, j = 10; i < j; i++, j--) { … }   // init; condition; update — all optional: for(;;)
for (String s : list) { … }   // enhanced for: arrays or any Iterable
```

**Enhanced for desugaring** (javac):
```java
// for (T x : iterable) body
for (Iterator<T> it = iterable.iterator(); it.hasNext(); ) { T x = it.next(); body }
// for (T x : array) body
T[] a$ = array; for (int i$ = 0; i$ < a$.length; i$++) { T x = a$[i$]; body }
```
That's why removing from a list inside a for-each throws `ConcurrentModificationException` (the iterator is fail-fast); use `iterator.remove()` or `removeIf`. A for-each over a `null` collection throws an NPE.

**Labels, `break`, `continue`**
```java
outer:
for (int i = 0; i < 3; i++)
    for (int j = 0; j < 3; j++) {
        if (j == 1) continue outer;   // next i
        if (i == 2) break outer;      // leave both loops
    }
```
A label can be put on any statement, including a plain block (`lbl: { … break lbl; … }`). Java has no `goto` (it's a reserved word with no meaning, like `const`).

**Unreachable code is a compile error:** `while (true) {} foo();` doesn't compile; `if (false) { foo(); }` does (deliberately allowed, for conditional compilation).

## 2. `switch`: four generations

### a) Classic switch statement (Java 1.0)
```java
switch (day) {
    case 1:
    case 7:  System.out.println("weekend"); break;
    case 2:  System.out.println("monday");   // FALL-THROUGH: no break
    default: System.out.println("weekday");
}
```
* Selector types: `byte, short, char, int` (and wrappers, via unboxing), **enum** (Java 5), **String** (Java 7). Not `long`, `float`, `double`, or `boolean` (until pattern matching).
* `case` labels must be compile-time constants and unique.
* A `null` selector throws an NPE (in old-style switch).
* `default` can be anywhere; it's chosen only if no case matches.

**How javac compiles it:** dense `int` cases become a `tableswitch` (O(1) jump table); sparse cases a `lookupswitch` (binary search). A **String switch** becomes `switch (s.hashCode())` followed by `equals` checks to rule out collisions, then a second switch on an index. An **enum switch** uses a synthetic `$SwitchMap$…[e.ordinal()]` array, so reordering enum constants doesn't break already-compiled switches.

### b) Switch expressions (JDK 14, JEP 361)
```java
int len = switch (day) {
    case MONDAY, FRIDAY, SUNDAY -> 6;     // arrow: no fall-through, comma-separated labels
    case TUESDAY                -> 7;
    case THURSDAY, SATURDAY     -> 8;
    case WEDNESDAY              -> {
        int k = compute();
        yield k * 2;                      // 'yield' returns a value from a block
    }
};
```
* An expression switch must be **exhaustive** (all enum constants or a `default`). For an enum covering all constants without `default`, javac adds a hidden default that throws `MatchException` (JDK 21; `IncompatibleClassChangeError` before) if a new constant appears at run time.
* The arrow form may also be used as a *statement* (no value).
* Mixing `case X:` and `case X ->` in one switch isn't allowed.
* `yield` also works in colon-style switch expressions: `case 1: yield "one";`.

### c) Pattern matching for switch (JDK 21, JEP 441)
```java
static String describe(Object o) {
    return switch (o) {
        case null                      -> "null!";                 // explicit null handling
        case Integer i when i > 100    -> "big int " + i;          // guard
        case Integer i                 -> "int " + i;
        case String s                  -> "string of length " + s.length();
        case int[] arr                 -> "int array " + arr.length;
        case Point(int x, int y)       -> "point " + x + "," + y;  // record pattern
        default                        -> "other " + o;
    };
}
```
* Any reference type can be the selector.
* **Dominance**: a more general pattern can't come before a more specific one (`case Integer i` before `case Integer i when …` is an error). Constants must come before patterns of the same type.
* `case null` can be combined: `case null, default -> …`. Without `case null`, a null selector still throws an NPE.
* **Exhaustiveness with sealed types**: if the selector is a sealed interface and every permitted subtype is covered, no `default` is needed, and adding a subtype makes old switches fail to compile (a good thing).
* Compiled to `invokedynamic` with `SwitchBootstraps.typeSwitch`.

### d) Unnamed patterns and primitive patterns
* `_` (JDK 22, JEP 456): `case Point(int x, _) -> …`, `case Circle _, Square _ -> "shape"`.
* Primitive types in patterns (preview in JDK 23–27: JEPs 455, 488, 507, 530): `switch (aLong) { case 1L -> …; case long l when l > 10 -> … }`, `switch (flag) { case true -> …; case false -> … }`, and `if (x instanceof byte b)` tests whether an `int` fits in a byte without loss.

## 3. Choosing a construct

```mermaid
flowchart TD
    A[Branch on a value] --> B{Need a result?}
    B -- yes --> C[switch expression with ->]
    B -- no --> D{Branch on type or shape?}
    D -- yes --> E[pattern switch + sealed types + record patterns]
    D -- no --> F{Few conditions / ranges?}
    F -- yes --> G[if / else-if]
    F -- no --> H[arrow switch statement]
```

## 4. Interview questions
1. **Why can't you switch on `long`?** Historically `tableswitch`/`lookupswitch` operate on `int`. Pattern switches accept any reference type (so `Long` works), and primitive patterns (preview) extend this to `long`.
2. **What does `yield` do, and why not `return`?** It produces the value of the enclosing switch expression; `return` would return from the method.
3. **What happens if you add an enum constant and don't recompile a class that has an exhaustive switch expression on it?** At run time the new constant hits the synthetic default, which throws `MatchException`.
4. **Is `default` required in a switch expression on a sealed interface?** No, provided every permitted subtype is covered.
5. **Output?** `int x = 2; switch (x) { case 1: System.out.print("1"); case 2: System.out.print("2"); case 3: System.out.print("3"); default: System.out.print("d"); }` prints **`23d`** (fall-through).

▶ Run: [`src/demos/SwitchDemo.java`](../src/main/java/com/javaprep/languagebasics/SwitchDemo.java)

➡️ Next: [04 — Strings](../../03-strings/notes/04-Strings.md)

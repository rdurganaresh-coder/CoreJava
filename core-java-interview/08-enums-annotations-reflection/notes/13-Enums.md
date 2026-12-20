# 13 — Enums in Depth

## 1. What `enum` compiles to
```java
public enum Planet { MERCURY(3.303e23, 2.44e6), EARTH(5.976e24, 6.378e6); … }
```
becomes roughly:
```java
public final class Planet extends java.lang.Enum<Planet> {           // final (unless constants have bodies → then sealed-like, with anonymous subclasses)
    public static final Planet MERCURY = new Planet("MERCURY", 0, 3.303e23, 2.44e6);
    public static final Planet EARTH   = new Planet("EARTH",   1, 5.976e24, 6.378e6);
    private static final Planet[] $VALUES = { MERCURY, EARTH };
    public static Planet[] values() { return $VALUES.clone(); }        // a NEW array every call
    public static Planet valueOf(String name) { return Enum.valueOf(Planet.class, name); }
    private Planet(String name, int ordinal, double mass, double radius) { super(name, ordinal); … }
}
```
* Constants are created in the static initialiser, once, by the JVM: thread-safe.
* Constructors are implicitly **private**; you can't call them, extend an enum, or create instances with reflection (`Constructor.newInstance` throws `IllegalArgumentException: Cannot reflectively create enum objects`).
* Serialization writes only the **name**; deserialization calls `valueOf`. So enums stay singletons even across serialization (no `readResolve` needed). This is why a single-element enum is the best singleton (Effective Java item 3).
* `values()` clones the array on every call: cache it (`private static final Planet[] ALL = values();`) in hot paths.

## 2. `java.lang.Enum` methods
`name()` (final, the declared identifier), `ordinal()` (position, 0-based: **don't** persist or base logic on it), `toString()` (returns `name()`, may be overridden), `compareTo` (by ordinal, final), `equals` (identity, final; so `==` is safe and preferred: it's null-safe and checked at compile time), `hashCode` (final, identity), `getDeclaringClass()`, `describeConstable()`, static `valueOf(Class, String)`. `valueOf("bad")` throws `IllegalArgumentException`; `valueOf(null)` throws `NullPointerException`.

## 3. Enums with state, behaviour and constant-specific bodies
```java
public enum Operation {
    PLUS("+")  { public int apply(int a, int b) { return a + b; } },
    MINUS("-") { public int apply(int a, int b) { return a - b; } },
    TIMES("*") { public int apply(int a, int b) { return a * b; } };

    private final String symbol;
    Operation(String symbol) { this.symbol = symbol; }
    public abstract int apply(int a, int b);                 // each constant must implement it
    private static final Map<String, Operation> BY_SYMBOL =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(o -> o.symbol, o -> o));
    public static Optional<Operation> fromSymbol(String s) { return Optional.ofNullable(BY_SYMBOL.get(s)); }
}
```
* A constant with a body is an **anonymous subclass**: `PLUS.getClass()` is `Operation$1`, but `PLUS.getDeclaringClass()` is `Operation`. Use `getDeclaringClass()` when you need the enum type.
* An enum constructor **can't access the enum's static fields** (they aren't initialised yet: the constants are created first). Build lookup maps in a static block or static field *after* the constants, as above.
* Enums can implement interfaces (the "extensible enum" pattern: `interface Op`, `enum BasicOp implements Op`, `enum ExtendedOp implements Op`).
* **Strategy enum**: a nested enum supplies per-constant policy (Effective Java's `PayrollDay` with `PayType.WEEKDAY/WEEKEND`), better than a switch inside each method.

## 4. EnumSet and EnumMap
* `EnumSet` is a **bit vector**: `RegularEnumSet` uses a single `long` (≤ 64 constants), `JumboEnumSet` a `long[]`. Every operation is a bit operation: fast and compact. Use it instead of int bit flags (`EnumSet.of(BOLD, ITALIC)`, `allOf`, `noneOf`, `range`, `complementOf`, `copyOf`).
* `EnumMap` is an **array indexed by ordinal**: faster than `HashMap`, iteration in declaration order, no null keys.
* Use `EnumMap` instead of indexing arrays by `ordinal()` (Effective Java item 37).

## 5. Enums in switch
* Classic: `case RED:` (unqualified constant names; qualified `Color.RED` allowed since JDK 21 in pattern-style switches).
* Arrow switch expressions are **exhaustive** over enums without `default`; a constant added later causes a `MatchException` at run time in old compiled code (chapter 03).
* javac compiles an enum switch through a synthetic `$SwitchMap$` array indexed by `ordinal()`.

## 6. Singleton with an enum
```java
public enum Registry {
    INSTANCE;
    private final Map<String, String> data = new ConcurrentHashMap<>();
    public void put(String k, String v) { data.put(k, v); }
}
```
Thread-safe, lazy-ish (initialised on first use of the class), serialization-safe, reflection-safe. Limitation: it can't extend another class (but can implement interfaces).

## 7. Interview questions
1. **Can an enum extend a class? Implement an interface? Have a constructor? Be instantiated with new?** No (it already extends `Enum`); yes; yes (private); no.
2. **Why is `==` OK for enums?** Exactly one instance per constant is guaranteed (JVM, serialization and reflection all protect it).
3. **Difference between `name()` and `toString()`?** `name()` is final and always the identifier; `toString()` can be overridden for display.
4. **Why shouldn't you rely on `ordinal()`?** Reordering or inserting constants changes it; persisted ordinals then point to the wrong constant. Store `name()` or an explicit code field (JPA: `@Enumerated(EnumType.STRING)`).
5. **How is an enum switch compiled?** Through a synthetic ordinal-indexed lookup array.
6. **Why is an enum the best singleton?** It handles serialization and reflection attacks for free.

▶ Run: [`EnumsDemo`](../src/main/java/com/javaprep/enumsannotationsreflection/EnumsDemo.java) · [`MyTypesafeEnum`](../src/main/java/com/javaprep/enumsannotationsreflection/MyTypesafeEnum.java) (how enums were hand-written before Java 5)

➡️ Next: [14 — Annotations & Reflection](14-Annotations-Reflection.md)

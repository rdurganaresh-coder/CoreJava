# 18 — Records, Sealed Types and Pattern Matching (Data-Oriented Programming)

## 1. Records (JDK 16, JEP 395)
```java
public record Money(BigDecimal amount, Currency currency) implements Comparable<Money> {
    public static final Money ZERO_INR = new Money(BigDecimal.ZERO, Currency.getInstance("INR"));   // static fields OK
    public Money {                                         // COMPACT canonical constructor: validate / normalise
        Objects.requireNonNull(amount); Objects.requireNonNull(currency);
        amount = amount.setScale(2, RoundingMode.HALF_EVEN);    // reassigning the parameter; fields are assigned after the body
    }
    public Money(String amount, String code) { this(new BigDecimal(amount), Currency.getInstance(code)); }   // must delegate to canonical
    public Money plus(Money o) { check(o); return new Money(amount.add(o.amount), currency); }               // "wither"-style methods
    @Override public int compareTo(Money o) { check(o); return amount.compareTo(o.amount); }
    private void check(Money o) { if (!currency.equals(o.currency)) throw new IllegalArgumentException("currency mismatch"); }
}
```
**What you get automatically:** `private final` fields per component, a canonical constructor, accessors `amount()` (not `getAmount()`), and `equals`/`hashCode`/`toString` based on all components (generated via `invokedynamic` + `ObjectMethods.bootstrap`).

**Rules:**
* Implicitly `final`; extends `java.lang.Record`; can implement interfaces; can't extend classes.
* No instance fields beyond the components (static fields, static methods and instance methods are fine).
* Every other constructor must delegate to the canonical constructor (`this(...)`).
* Accessors can be overridden (e.g. return defensive copies) but must keep the same name and return type.
* Records are **shallowly** immutable: `record Team(List<String> members)` still lets callers mutate the list unless you `List.copyOf` it in the compact constructor.
* Local records (in methods) are implicitly static; records nested in classes are implicitly static.
* Serialization uses the canonical constructor (chapter 20); reflection: `Class.isRecord()`, `getRecordComponents()`.
* Annotations on components propagate to fields, accessors and constructor parameters depending on their `@Target`.
* Records with arrays: `equals` compares array **references** (override `equals`/`hashCode` with `Arrays.equals` if needed).

**Records vs Lombok `@Value` vs a classic class:** records are a language feature (no annotation processor) with stricter semantics (no inheritance, no extra state); they are "nominal tuples": transparent data carriers.

## 2. Sealed classes and interfaces (JDK 17, JEP 409)
Covered in chapter 07: `sealed interface Shape permits Circle, Square, Rect`. Subclasses are `final`, `sealed` or `non-sealed`. Together with records this gives **algebraic data types**: sum types (sealed: "a Shape is one of…") of product types (records: "a Circle has a radius").

## 3. Pattern matching, step by step

| Feature | JDK (final) | Example |
|---|---|---|
| `instanceof` pattern | 16 (JEP 394) | `if (o instanceof String s && !s.isEmpty())` |
| switch patterns + guards (`when`) + `case null` | 21 (JEP 441) | `case Integer i when i > 0 ->` |
| record patterns (nested deconstruction) | 21 (JEP 440) | `case Line(Point(var x1, var y1), Point p2) ->` |
| unnamed variables and patterns `_` | 22 (JEP 456) | `case Circle _ ->`, `catch (Exception _)`, `for (var _ : list)` |
| primitive types in patterns | preview 23–27 (JEPs 455, 488, 507, 530; still preview in 27) | `case int i when i > 10 ->`, `x instanceof byte b` |

**Flow scoping**: a binding is in scope wherever the compiler can prove the match succeeded:
```java
if (!(o instanceof String s)) return;
System.out.println(s.length());          // s is in scope here
```

**Exhaustiveness**: a switch over a sealed type with all permitted subtypes covered needs no `default`. Record patterns nest, and exhaustiveness is checked through the nesting (`case Pair(A a, A a2)`, `case Pair(A a, B b)`, … must cover all combinations).

**Dominance**: `case CharSequence cs` before `case String s` is a compile error (the second is unreachable). Guarded patterns don't dominate unguarded ones of the same type.

## 4. Data-oriented programming: the expression evaluator
```java
sealed interface Expr permits Num, Add, Mul, Neg {}
record Num(int value) implements Expr {}
record Add(Expr left, Expr right) implements Expr {}
record Mul(Expr left, Expr right) implements Expr {}
record Neg(Expr e) implements Expr {}

static int eval(Expr e) {
    return switch (e) {
        case Num n -> n.value();
        case Add(var l, var r) -> eval(l) + eval(r);
        case Mul(var l, var r) -> eval(l) * eval(r);
        case Neg(var inner) -> -eval(inner);
    };                                   // no default: the compiler checks every Expr is handled
}
static Expr simplify(Expr e) {
    return switch (e) {
        case Mul(Num(var a), var r) when a == 0 -> new Num(0);
        case Mul(Num(var a), var r) when a == 1 -> simplify(r);
        case Add(var l, Num(var b)) when b == 0 -> simplify(l);
        case Neg(Neg(var inner)) -> simplify(inner);
        default -> e;
    };
}
```
Compared to the Visitor pattern: no `accept`/`visit` boilerplate, operations live outside the data, and adding a new operation is a new method. The trade-off (the "expression problem"): adding a new *type* forces you to update every switch, but the compiler tells you exactly where.

## 5. Interview questions
1. **Can a record have instance fields? Extend a class? Be mutable?** No; no (it extends `Record`); fields are final, but referenced objects can be mutable.
2. **What's a compact constructor?** A canonical constructor without a parameter list; it validates or normalises parameters, and the fields are assigned after it runs.
3. **Are records good JPA entities?** No: JPA needs a no-arg constructor, mutable state and proxies. They're good DTOs and projections.
4. **What do sealed types add to pattern matching?** Exhaustiveness checking without `default`, so new subtypes produce compile errors at every switch.
5. **What's a record pattern?** Deconstructing a record in a pattern: `if (o instanceof Point(int x, int y))`.
6. **How do records implement equals/hashCode/toString?** `invokedynamic` with the `ObjectMethods` bootstrap, which builds method handles over the component accessors.

▶ Run: [`RecordsSealedPatternsDemo`](../src/main/java/com/javaprep/modernjava/RecordsSealedPatternsDemo.java) · [`ExpressionEvaluator`](../src/main/java/com/javaprep/modernjava/ExpressionEvaluator.java) · [`ModernApisDemo`](../src/main/java/com/javaprep/modernjava/ModernApisDemo.java)

➡️ Next: [22 — Java 8 → 28: Every Feature by Version](22-Java-Versions-8-to-28.md)

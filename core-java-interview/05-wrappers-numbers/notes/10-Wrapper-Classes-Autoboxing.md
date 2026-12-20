# 10 — Wrapper Classes, Autoboxing, Caches and Their Traps

## 1. The wrappers
```
                   Object
                     │
     ┌───────────────┼───────────────┬───────────┐
   Number        Character        Boolean    (all final, immutable)
     │
 Byte Short Integer Long Float Double   (+ BigInteger, BigDecimal, AtomicInteger, AtomicLong…)
```
Why they exist: generics and collections need objects (`List<int>` is illegal, until Valhalla), `null` as "no value", utility methods (`Integer.parseInt`, `Character.isDigit`), and constants (`Integer.MAX_VALUE`).

## 2. Autoboxing and unboxing (Java 5) — what javac actually writes
```java
Integer a = 5;          // Integer a = Integer.valueOf(5);
int b = a;              // int b = a.intValue();
a++;                    // a = Integer.valueOf(a.intValue() + 1);   ← a NEW object each time
list.add(7);            // list.add(Integer.valueOf(7));
```

## 3. The Integer cache
`Integer.valueOf(int)` returns cached instances for **−128 to 127** (`IntegerCache`; the upper bound is configurable with `-XX:AutoBoxCacheMax=` or `-Djava.lang.Integer.IntegerCache.high`).

```java
Integer x = 127, y = 127;   x == y   // true  (same cached object)
Integer p = 128, q = 128;   p == q   // false (two objects)
p.equals(q)                          // true  ← always use equals
Integer.valueOf(127) == Integer.valueOf(127)   // true
new Integer(127) == new Integer(127)           // false (constructor deprecated since 9, for removal since 16)
```

| Wrapper | Cached range |
|---|---|
| `Byte`, `Short`, `Integer`, `Long` | −128 … 127 (only Integer's upper bound is configurable) |
| `Character` | 0 … 127 |
| `Boolean` | `TRUE`, `FALSE` (always) |
| `Float`, `Double` | no cache |

`src/demos/WrappersDemo.java` shows the cache in action.

## 4. Boxing traps

**① NullPointerException on unboxing**
```java
Map<String, Integer> counts = new HashMap<>();
int c = counts.get("missing");            // NPE: null.intValue()
Integer maybe = null;
if (maybe == 0) { }                       // NPE: comparing to a primitive unboxes
```

**② The ternary unboxing NPE**
```java
Integer i = null;
Integer r = true ? i : 0;   // NPE! One operand is int → the whole ternary is int → i is unboxed
Integer r2 = true ? i : Integer.valueOf(0);   // OK: both Integer → no unboxing, r2 == null
```

**③ `==` between wrapper and primitive unboxes; between two wrappers compares references**
```java
Integer a = 1000; int b = 1000; Long c = 1000L;
a == b          // true (unboxed)
a.equals(1000)  // true
c.equals(1000)  // FALSE: 1000 boxes to Integer, and Long.equals requires a Long
c.equals(1000L) // true
new HashSet<Long>(List.of(1L)).contains(1)   // false for the same reason
```

**④ Overloading and boxing**: `List<Integer>.remove(1)` removes the element at **index** 1 (an exact match beats boxing). Use `remove(Integer.valueOf(1))`.

**⑤ Performance**
```java
Long sum = 0L;                                   // accidental boxing
for (long i = 0; i < 1_000_000; i++) sum += i;   // allocates ~1M Long objects
```
Use primitives in hot paths; use `IntStream` / `mapToInt` instead of `Stream<Integer>`; use primitive collections (Eclipse Collections, fastutil) for large data.

**⑥ Comparing with `compareTo` / Comparators**: `(a, b) -> a - b` overflows for large values; use `Integer.compare(a, b)` or `Comparator.naturalOrder()`.

## 5. Useful static methods

| Purpose | Methods |
|---|---|
| Parsing | `Integer.parseInt("42")` (primitive), `Integer.valueOf("42")` (object), `parseInt("ff", 16)`, `parseUnsignedInt`, `Integer.decode("0x1F")`; `NumberFormatException` for bad input |
| Formatting | `Integer.toString(i, radix)`, `toBinaryString`, `toHexString`, `toOctalString`, `String.valueOf` |
| Comparison | `Integer.compare`, `compareUnsigned`, `signum`, `max`, `min`, `sum` (handy as method references) |
| Bits | `bitCount`, `highestOneBit`, `lowestOneBit`, `numberOfLeadingZeros`, `numberOfTrailingZeros`, `reverse`, `reverseBytes`, `rotateLeft/Right`, `compress`/`expand` (JDK 19) |
| Unsigned | `toUnsignedLong`, `divideUnsigned`, `remainderUnsigned`, `toUnsignedString` |
| Hashing | `Integer.hashCode(i)` = i; `Long.hashCode(l)` = `(int)(l ^ (l >>> 32))`; `Double.hashCode(d)` from `doubleToLongBits`; `Boolean.hashCode` = 1231 / 1237 |
| Character | `isDigit`, `isLetter`, `isLetterOrDigit`, `isWhitespace`, `isUpperCase`, `toUpperCase`, `getNumericValue`, `isSurrogate`, `toChars(codePoint)`, `getName(cp)` |
| Double | `isNaN`, `isInfinite`, `isFinite`, `compare`, `doubleToLongBits`, `MIN_VALUE` (smallest **positive** value, 4.9e-324, a classic trap) |

## 6. BigInteger and BigDecimal
* Immutable arbitrary-precision numbers; every operation returns a new object.
* `BigDecimal`: always construct from a **String** or `BigDecimal.valueOf(double)` (which uses `Double.toString`), never `new BigDecimal(0.1)`.
* `equals` compares **value and scale**: `new BigDecimal("2.0").equals(new BigDecimal("2.00"))` is **false**; `compareTo` gives 0. So `HashSet<BigDecimal>` may hold "duplicates"; `TreeSet` won't.
* Division needs a scale or `MathContext`: `a.divide(b)` throws `ArithmeticException` for non-terminating decimals (1/3); use `a.divide(b, 2, RoundingMode.HALF_EVEN)`.
* `RoundingMode.HALF_EVEN` is banker's rounding.
* `src/custom/MyBigInteger.java` implements add, multiply and compare from scratch.

## 7. Interview questions
1. **Output of `Integer a = 127, b = 127; a == b` and with 128?** `true`, `false` (the cache).
2. **Why does `Long l = 10L; l.equals(10)` return false?** `10` boxes to Integer; `Long.equals` checks `instanceof Long`.
3. **Can autoboxing cause an NPE?** Yes: unboxing null (map lookups, ternaries, comparisons with primitives).
4. **Difference between `parseInt` and `valueOf`?** Primitive vs (possibly cached) Integer object.
5. **Are wrapper classes immutable? Why does `a++` work?** Yes; `a++` rebinds `a` to a new object.
6. **Why is `new Integer(x)` deprecated?** It always allocates, defeating the cache, and it blocks future migration of wrappers to value classes (Valhalla), where identity won't exist.

▶ Run: [`src/demos/WrappersDemo.java`](../src/main/java/com/javaprep/wrappersnumbers/WrappersDemo.java) · [`src/custom/MyBigInteger.java`](../src/main/java/com/javaprep/wrappersnumbers/MyBigInteger.java)

➡️ Next: [11 — Exceptions](../../06-exceptions/notes/11-Exceptions.md)

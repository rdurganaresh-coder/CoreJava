# 02 — Data Types, Variables and Operators

## 1. The eight primitive types

| Type | Size | Range | Default (fields) | Wrapper | Literal |
|---|---|---|---|---|---|
| `byte` | 8 bit | −128 … 127 | 0 | Byte | `(byte) 10` |
| `short` | 16 bit | −32,768 … 32,767 | 0 | Short | `(short) 10` |
| `int` | 32 bit | −2³¹ … 2³¹−1 (≈ ±2.1 billion) | 0 | Integer | `10`, `0x1F`, `017`, `0b1010`, `1_000_000` |
| `long` | 64 bit | −2⁶³ … 2⁶³−1 | 0L | Long | `10L` |
| `float` | 32 bit IEEE 754 | ±3.4e38, ~7 significant digits | 0.0f | Float | `1.5f` |
| `double` | 64 bit IEEE 754 | ±1.8e308, ~15–16 digits | 0.0d | Double | `1.5`, `1e-3` |
| `char` | 16 bit **unsigned** | 0 … 65,535 (`'\u0000'`–`'\uffff'`) | `'\u0000'` | Character | `'A'`, `'\n'`, `'\u0041'` |
| `boolean` | JVM-dependent (int on the stack, 1 byte in arrays) | true/false | false | Boolean | `true` |

* **Local variables have no default**: using one before assignment is a compile error ("definite assignment").
* `char` is a UTF-16 **code unit**, not a character: emoji such as 😀 need two chars (a surrogate pair).
* Octal trap: `int x = 010;` is **8**.

## 2. Reference types
Classes, interfaces, arrays, enums, records. The variable holds a **reference** (a pointer, possibly compressed) or `null`. Java is **always pass-by-value**: for references, the *reference* is copied, so a method can mutate the object but can't make the caller's variable point elsewhere.

```java
void reassign(StringBuilder sb) { sb.append("!"); sb = new StringBuilder("new"); }
var s = new StringBuilder("hi"); reassign(s);   // s is "hi!" — the append is visible, the reassignment isn't
```

## 3. Conversions

```
Widening (implicit, safe):   byte → short → int → long → float → double
                                       char ↗
```

* `int → float` and `long → float/double` are widening but can **lose precision**: `(float) 16_777_217` is `1.6777216E7`.
* Narrowing needs a cast and **truncates bits**: `(byte) 200` is −56, `(int) 3.99` is 3, `(int) -3.99` is −3 (towards zero), `(int) Double.NaN` is 0, `(int) 1e20` is `Integer.MAX_VALUE` (floating-point to int saturates).
* **Binary numeric promotion**: in `a + b`, `byte`/`short`/`char` operands are promoted to `int`. So `byte b = 1; b = b + 1;` doesn't compile, but `b += 1;` and `b++` do, because **compound assignment contains an implicit cast**: `b += 1` means `b = (byte)(b + 1)`.
* Compile-time constants may be narrowed implicitly: `byte b = 10;` is fine, `final int k = 10; byte c = k;` is fine, `int k = 10; byte c = k;` isn't.
* `char c = 'A' + 1;` gives `'B'` (a constant expression); `char c = ch + 1;` fails (int).

## 4. Integer overflow and arithmetic traps

```java
Integer.MAX_VALUE + 1          // -2147483648 (wraps silently, two's complement)
Math.addExact(Integer.MAX_VALUE, 1)   // throws ArithmeticException
Math.abs(Integer.MIN_VALUE)    // -2147483648 (no positive counterpart!)
-7 / 2   // -3 (truncates towards zero)      -7 % 2   // -1 (sign follows the dividend)
Math.floorDiv(-7, 2) // -4                    Math.floorMod(-7, 2) // 1
1 / 0    // ArithmeticException               1.0 / 0  // Infinity
0.0 / 0  // NaN                               5 % 0.0  // NaN
long micros = 24 * 60 * 60 * 1000 * 1000;    // overflow in int arithmetic BEFORE assignment → 500654080
long ok     = 24L * 60 * 60 * 1000 * 1000;   // 86400000000
```

The midpoint bug: `(lo + hi) / 2` overflows for large indexes; use `lo + (hi - lo) / 2` or `(lo + hi) >>> 1`.

## 5. Floating point (IEEE 754)

```
double = 1 sign bit | 11 exponent bits | 52 fraction bits
```
* Binary fractions can't represent 0.1 exactly: `0.1 + 0.2 == 0.3` is **false** (0.30000000000000004).
* **Never** use `float`/`double` for money: use `BigDecimal` (constructed from a **String**, since `new BigDecimal(0.1)` is 0.1000000000000000055511151231257827…) or long cents.
* `NaN != NaN` is true; test with `Double.isNaN(x)`. But `Double.valueOf(Double.NaN).equals(Double.NaN)` is **true** and `0.0 == -0.0` is true while `Double.valueOf(0.0).equals(-0.0)` is **false** (`equals` compares bits).
* Comparing doubles: `Math.abs(a - b) < 1e-9`, or `Double.compare`.
* `strictfp` became redundant in JDK 17 (JEP 306): all floating point is strict again.
* `Math.round(-2.5)` is −2 (rounds half **up** towards +∞); `Math.rint(2.5)` is 2.0 (half-even).

## 6. Operators and precedence (highest first)

| Level | Operators | Associativity |
|---|---|---|
| postfix | `x++` `x--` | left |
| unary | `++x` `--x` `+x` `-x` `~` `!` `(cast)` | right |
| multiplicative | `*` `/` `%` | left |
| additive | `+` `-` (and string `+`) | left |
| shift | `<<` `>>` `>>>` | left |
| relational | `<` `>` `<=` `>=` `instanceof` | left |
| equality | `==` `!=` | left |
| bitwise AND / XOR / OR | `&` then `^` then `\|` | left |
| logical AND / OR | `&&` then `\|\|` (short-circuit) | left |
| ternary | `? :` | right |
| assignment | `=` `+=` `-=` … `>>>=` | right |
| lambda / switch arrow | `->` | right |

**Operands are evaluated left to right**, fully, before the operator is applied (JLS 15.7):

```java
int i = 1;
i = i++ + ++i;     // 1 + 3 → i = 4
int j = 5;
j = j++;           // j stays 5: the old value is saved, j is incremented, then the saved value is assigned
int[] a = {0, 0}; int k = 0;
a[k] = k = 1;      // a[0] = 1 (the array index is evaluated before the right side)
```

## 7. Bitwise and shift operators

```java
5 & 3   // 1      0101 & 0011
5 | 3   // 7
5 ^ 3   // 6
~5      // -6     (~x == -x - 1)
-16 >> 2   // -4   arithmetic shift: copies the sign bit
-16 >>> 2  // 1073741820   logical shift: fills with zeros
1 << 33    // 2 !  the shift distance is masked: int uses the low 5 bits (33 & 31 = 1), long the low 6
```

Common tricks: `n & (n - 1)` clears the lowest set bit (power-of-two test: `n > 0 && (n & (n-1)) == 0`); `n & -n` isolates the lowest set bit; `x ^ x = 0` (find the unique element); `(n >> 31) | (-n >>> 31)` is the signum. The JDK has `Integer.bitCount`, `highestOneBit`, `numberOfTrailingZeros`, `reverse`, `rotateLeft`, `compress`/`expand` (JDK 19).

`HashMap` uses `h ^ (h >>> 16)` to spread hash bits and `(n - 1) & hash` instead of `%` (the table length is a power of two).

## 8. `&&` vs `&`
`&&` and `||` short-circuit: the right side runs only if needed. `&` and `|` on booleans always evaluate both sides. `if (s != null && s.length() > 0)` is safe; with `&` it would throw an NPE.

## 9. `var` (local variable type inference, JDK 10)

```java
var list = new ArrayList<String>();   // ArrayList<String>
var x = 10;                          // int
var y = 10L;                         // long
for (var e : map.entrySet()) { }     // Map.Entry<K, V>
```
Not allowed: fields, method parameters (except lambda parameters, JDK 11: `(var a, var b) -> …`, useful for annotations), return types, `var x;` without an initialiser, `var n = null;`, array initialisers `var a = {1, 2};`. `var` is a reserved *type name*, not a keyword, so `int var = 5;` still compiles.

Trap: `var list = new ArrayList<>();` infers `ArrayList<Object>`.

## 10. `final` variables, constants, scope
* `final int x = 5;` can't be reassigned. A `final` reference can't be repointed, but the object can still be mutated.
* A *compile-time constant* (`static final` primitive or String with a constant initialiser) is **inlined** into using classes. Change it and recompile only the defining class, and the callers keep the old value.
* **Effectively final**: never reassigned after initialisation. Lambdas and inner classes may capture only final or effectively final locals.
* Shadowing: a local can shadow a field (use `this.x`); a local can't shadow another local in an enclosing block.

## 11. Arrays
* Objects with a fixed `length`. Created zero/null-filled: `new int[5]`, `new String[3]`, `int[][] m = new int[3][]` (jagged).
* Covariant: `Object[] o = new String[2]; o[0] = 1;` compiles but throws **ArrayStoreException** at run time (generics are invariant precisely to avoid this).
* `int[] a, b;` declares two arrays; `int a[], b;` declares an array and an int.
* `Arrays.toString`, `deepToString`, `sort` (dual-pivot quicksort for primitives, TimSort for objects), `binarySearch`, `fill`, `copyOf`, `copyOfRange`, `equals`, `deepEquals`, `hashCode`, `asList` (fixed size, backed by the array), `stream`, `setAll`, `parallelPrefix`, `mismatch`, `compare`.
* `a.clone()` is shallow; `System.arraycopy` is an intrinsic.

## 12. Interview quick-fire
| Q | A |
|---|---|
| `System.out.println('a' + 'b');` | `195` (char + char is int) |
| `System.out.println("" + 'a' + 'b');` | `ab` |
| `System.out.println(1 + 2 + "3" + 4 + 5);` | `3345` |
| `short s = 1; s = s + 1;` | compile error |
| `char c = 65;` | `A` (constant fits) |
| `System.out.println(0.1f == 0.1);` | `false` |
| `System.out.println((int) 'a');` | `97` |
| `System.out.println(10 >> 1 + 1);` | `2` (`+` binds tighter than `>>`) |
| `Integer.MIN_VALUE == -Integer.MIN_VALUE` | `true` |
| `long l = Integer.MAX_VALUE + 1;` | `-2147483648` |

▶ Run: [`src/demos/PrimitivesOperatorsDemo.java`](../src/main/java/com/javaprep/languagebasics/PrimitivesOperatorsDemo.java)

➡️ Next: [03 — Control Flow & Switch](03-Control-Flow-Switch.md)

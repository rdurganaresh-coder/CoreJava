# 27 — 50 "What's the Output?" Puzzles (Verified by Running)

Every answer below was produced by running [`TrickyOutputs.java`](../src/main/java/com/javaprep/interviewprep/TrickyOutputs.java) on Java 21. Cover the answer, predict it, then check. Topics are mixed on purpose, as in real interviews.

> More puzzles: 48 concurrency puzzles in [`15-concurrency/notes/19-Interview-Questions.md`](../../15-concurrency/notes/19-Interview-Questions.md) and the collections puzzles in [`14-collections`](../../14-collections/README.md).

### Q1. String pool
```java
String a = "java";
String b = "ja" + "va";
String c = new String("java");
System.out.println((a == b) + " " + (a == c) + " " + (a == c.intern()));
```
**Output:** `true false true`  
**Why:** Constant expressions are folded at compile time and interned; `new String` creates a separate heap object; `intern()` returns the pool copy.

### Q2. String concat at run time
```java
String s1 = "ja"; String s2 = s1 + "va";
System.out.println(s2 == "java");
```
**Output:** `false`  
**Why:** `s1` isn't a constant variable (not final), so the concatenation runs at run time and creates a new object.

### Q3. String immutability
```java
String s = "hello"; s.concat(" world"); s.toUpperCase();
System.out.println(s);
```
**Output:** `hello`  
**Why:** Strings are immutable; `concat` and `toUpperCase` return new strings that were discarded.

### Q4. char arithmetic
```java
System.out.println('a' + 'b' + "c");
System.out.println("c" + 'a' + 'b');
```
**Output:** `195c | cab`  
**Why:** Left to right: `'a' + 'b'` is int addition (97 + 98 = 195), then string concatenation. Once a String is on the left, chars are appended.

### Q5. Mixed + evaluation
```java
System.out.println(1 + 2 + "3" + 4 + 5);
```
**Output:** `3345`  
**Why:** `1 + 2` = 3 (int), then everything after the first String is concatenation.

### Q6. Integer cache
```java
Integer a = 127, b = 127, c = 128, d = 128;
System.out.println((a == b) + " " + (c == d));
```
**Output:** `true false`  
**Why:** `Integer.valueOf` caches −128…127; 128 creates two objects. Compare wrappers with `equals`.

### Q7. Long.equals with an int
```java
Long l = 10L;
System.out.println(l.equals(10) + " " + l.equals(10L) + " " + (l == 10));
```
**Output:** `false true true`  
**Why:** `10` boxes to `Integer`, and `Long.equals` requires a `Long`; `l == 10` unboxes and compares numerically.

### Q8. Ternary unboxing
```java
Integer x = null;
Integer y = true ? x : 0;   // ?
```
**Output:** `NullPointerException`  
**Why:** One operand is `int`, so the whole ternary has type `int` and `x` is unboxed: NPE.

### Q9. Overloading with null
```java
static String overload(Object o) / overload(String s)
System.out.println(overload(null));
```
**Output:** `String`  
**Why:** Both overloads accept null; `String` is more specific than `Object`.

### Q10. Widening beats boxing
```java
static String widen(long x) / widen(Integer x)
System.out.println(widen(5));
```
**Output:** `long`  
**Why:** Overload resolution phase 1 (widening, no boxing) finds `long` before phase 2 (boxing).

### Q11. Boxing beats varargs
```java
static String varargs(int... x) / varargs(Object x)
System.out.println(varargs(5));
```
**Output:** `Object`  
**Why:** Boxing to `Integer` → `Object` (phase 2) is tried before varargs (phase 3).

### Q12. Overload uses the static type
```java
Object o = "text";
System.out.println(overload(o));
```
**Output:** `Object`  
**Why:** Overloads are chosen at compile time from the **declared** type (`Object`).

### Q13. finally overrides return
```java
static int f() { try { return 1; } finally { return 2; } }
```
**Output:** `2`  
**Why:** A `return` in finally replaces the try's return value (and would swallow exceptions). Never do this.

### Q14. finally can't change a returned primitive
```java
static int f() { int x = 10; try { return x; } finally { x = 20; } }
```
**Output:** `10`  
**Why:** The return value (10) is saved before finally runs; reassigning the local afterwards has no effect.

### Q15. Exception flow
```java
try { System.out.print("A"); int z = 1 / 0; System.out.print("B"); }
catch (ArithmeticException e) { System.out.print("C"); }
finally { System.out.print("D"); }
System.out.print("E");
```
**Output:** `ACDE`  
**Why:** The exception skips "B"; catch prints C; finally always runs; execution continues after the try.

### Q16. Field hiding vs overriding
```java
Parent p = new Child();
System.out.println(p.name + " " + p.m() + " " + ((Parent) p).s());
```
**Output:** `P C.m static P`  
**Why:** Fields and static methods are resolved by the static type (`Parent`); instance methods dispatch on the run-time type.

### Q17. Overridable call in constructor
```java
class Parent { Parent() { init(); } void init() {} }
class Child extends Parent { int v = 5; void init() { seenV = v; } }
new Child(); System.out.println(Child.seenV);
```
**Output:** `0`  
**Why:** `Parent()` calls the overridden `init()` before `Child`'s field initialisers run, so `v` is still 0.

### Q18. Class wins over interface default
```java
interface Greeter { default String hi() { return "Greeter"; } }
class Base { public String hi() { return "Base"; } }
class Impl extends Base implements Greeter {}
System.out.println(new Impl().hi());
```
**Output:** `Base`  
**Why:** "Class wins": a method inherited from a superclass beats an interface default.

### Q19. Static counter
```java
new Counter(); new Counter(); new Counter();
System.out.println(Counter.count);
```
**Output:** `3`  
**Why:** A static field is shared by all instances; each constructor call increments it.

### Q20. Post-increment assignment
```java
int i = 5; i = i++;
System.out.println(i);
```
**Output:** `5`  
**Why:** `i++` yields the old value (5), increments i, then the assignment writes the old value back.

### Q21. Pre and post increment
```java
int i = 1; int r = i++ + ++i + i--;
System.out.println(r + " " + i);
```
**Output:** `7 2`  
**Why:** `i++` → 1 (i=2), `++i` → 3 (i=3), `i--` → 3 (i=2): 1 + 3 + 3 = 7, i = 2.

### Q22. Compound assignment cast
```java
byte b = 10; b += 120; System.out.println(b);
```
**Output:** `-126`  
**Why:** `b += 120` means `b = (byte)(b + 120)`: 130 doesn't fit in a byte and wraps to −126.

### Q23. Integer overflow
```java
System.out.println(Integer.MAX_VALUE + 1);
System.out.println(Math.abs(Integer.MIN_VALUE));
```
**Output:** `-2147483648 | -2147483648`  
**Why:** Two's complement wraps around; `MIN_VALUE` has no positive counterpart, so `abs` returns it unchanged.

### Q24. Floating point
```java
System.out.println(0.1 + 0.2 == 0.3);
System.out.println(0.1f + 0.2f == 0.3f);
```
**Output:** `false | true`  
**Why:** In double, 0.1 + 0.2 = 0.30000000000000004. In float, the rounding happens to land exactly on 0.3f. Never compare floating point with ==.

### Q25. Division by zero
```java
System.out.println(1.0 / 0 + " " + -1.0 / 0 + " " + 0.0 / 0);
```
**Output:** `Infinity -Infinity NaN`  
**Why:** Floating-point division by zero gives ±Infinity, and 0.0/0 gives NaN (integer division by zero throws).

### Q26. Math.round
```java
System.out.println(Math.round(2.5) + " " + Math.round(-2.5) + " " + Math.round(-2.6));
```
**Output:** `3 -2 -3`  
**Why:** `Math.round` is floor(x + 0.5): −2.5 + 0.5 = −2.0 → −2; −2.6 + 0.5 = −2.1 → floor is −3.

### Q27. Shift masking
```java
System.out.println(1 << 32);
System.out.println(1L << 32);
```
**Output:** `1 | 4294967296`  
**Why:** Shift distance is masked: for int, `32 & 31 = 0`, so `1 << 32 == 1`. For long the mask is 63.

### Q28. Switch fall-through
```java
int x = 2; String s = "";
switch (x) { case 1: s += "1"; case 2: s += "2"; case 3: s += "3"; default: s += "D"; }
```
**Output:** `23D`  
**Why:** Without `break`, execution falls through from the matching case to the following ones, including default.

### Q29. List.remove overloads
```java
List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
l.remove(1); l.remove(Integer.valueOf(1));
System.out.println(l);
```
**Output:** `[3]`  
**Why:** `remove(1)` removes the element at **index** 1 (value 2); `remove(Integer.valueOf(1))` removes the value 1.

### Q30. Arrays.asList is fixed-size
```java
List<String> l = Arrays.asList("a", "b");
l.set(0, "z"); l.add("c");
```
**Output:** `[z, b] then UnsupportedOperationException`  
**Why:** `Arrays.asList` is a fixed-size view backed by the array: `set` works, `add`/`remove` throw.

### Q31. Arrays.asList with int[]
```java
int[] arr = {1, 2, 3};
System.out.println(Arrays.asList(arr).size());
```
**Output:** `1`  
**Why:** Generics can't hold primitives, so `asList(int[])` produces a `List<int[]>` with a single element.

### Q32. HashSet with a mutable key
```java
List<Integer> key = new ArrayList<>(List.of(1));
Set<List<Integer>> set = new HashSet<>(); set.add(key);
key.add(2);
System.out.println(set.contains(key) + " " + set.size());
```
**Output:** `false 1`  
**Why:** The key's hashCode changed after insertion, so lookup searches the wrong bucket; the entry is stranded.

### Q33. HashMap null key
```java
Map<String, Integer> m = new HashMap<>();
m.put(null, 1); m.put(null, 2);
System.out.println(m.get(null) + " " + m.size());
```
**Output:** `2 1`  
**Why:** HashMap allows one null key; the second put replaces the value.

### Q34. TreeSet uses compareTo, not equals
```java
Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
s.add("Java"); s.add("JAVA"); s.add("java");
System.out.println(s);
```
**Output:** `[Java]`  
**Why:** A TreeSet considers elements equal when the comparator returns 0, regardless of `equals`.

### Q35. ConcurrentModificationException
```java
List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
for (Integer i : l) if (i == 1) l.remove(i);
```
**Output:** `ConcurrentModificationException`  
**Why:** The for-each iterator is fail-fast: a structural modification makes the next `next()` throw.

### Q36. The removal that does NOT throw
```java
List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
for (Integer i : l) if (i == 2) l.remove(i);   // removing the SECOND-TO-LAST element
System.out.println(l);
```
**Output:** `[1, 3]`  
**Why:** Removing the second-to-last element shrinks the list so `hasNext()` returns false before `next()` can check modCount: the loop just ends.

### Q37. Stream laziness
```java
Stream.of(1, 2, 3).peek(System.out::print).map(x -> x * 2);
System.out.println("done");
```
**Output:** `done`  
**Why:** Streams are lazy: with no terminal operation, `peek` never runs.

### Q38. Stream short-circuit order
```java
Stream.of("a", "bb", "ccc").filter(s -> { print("f" + s); return s.length() > 1; })
      .map(s -> { print("m" + s); return s; }).findFirst();
```
**Output:** `fa fbb mbb`  
**Why:** Elements flow one at a time through the whole pipeline; `findFirst` stops as soon as "bb" passes the filter, so "ccc" is never examined.

### Q39. Collectors.toMap duplicate keys
```java
Stream.of("ab", "ac").collect(Collectors.toMap(s -> s.charAt(0), s -> s));
```
**Output:** `IllegalStateException: Duplicate key a (attempted merging values ab and ac)`  
**Why:** `toMap` without a merge function throws on duplicate keys; pass `(a, b) -> a` or use `groupingBy`.

### Q40. Enum constructor timing
```java
enum Color { RED, GREEN; Color() { log("ctor " + name()); } }
Color.GREEN.ordinal();  // what was logged?
```
**Output:** `[ctor RED, ctor GREEN]`  
**Why:** All enum constants are constructed together when the enum class initialises, in declaration order.

### Q41. Enum switch / values
```java
System.out.println(Color.valueOf("GREEN").compareTo(Color.RED) + " " + Color.values().length);
```
**Output:** `1 2`  
**Why:** `compareTo` compares ordinals (1 − 0); `values()` returns all constants.

### Q42. equals without hashCode
```java
class K { int v; K(int v) { this.v = v; } public boolean equals(Object o) { return o instanceof K k && k.v == v; } }
Set<K> s = new HashSet<>(); s.add(new K(1)); s.add(new K(1));
System.out.println(s.size());
```
**Output:** `2`  
**Why:** Without `hashCode`, the two equal objects get different identity hashes and land in different buckets.

### Q43. Record equality
```java
record P(int x, int[] arr) {}
System.out.println(new P(1, new int[]{1}).equals(new P(1, new int[]{1})));
```
**Output:** `false`  
**Why:** Records compare arrays by reference (`Object.equals`); override equals with `Arrays.equals` for array components.

### Q44. Static method via null reference
```java
Parent p = null;
System.out.println(p.s());
```
**Output:** `static P`  
**Why:** Static methods are bound at compile time to the declared type; no object is dereferenced, so no NPE.

### Q45. String switch and hashCode collision
```java
System.out.println("Aa".hashCode() == "BB".hashCode());
System.out.println("Aa".equals("BB"));
```
**Output:** `true | false`  
**Why:** Equal hash codes don't imply equality; hash collisions are normal and resolved with `equals`.

### Q46. StringBuilder equals
```java
System.out.println(new StringBuilder("a").equals(new StringBuilder("a")));
System.out.println("a".contentEquals(new StringBuilder("a")));
```
**Output:** `false | true`  
**Why:** `StringBuilder` doesn't override `equals` (identity comparison); use `contentEquals` or compare `toString()`.

### Q47. split surprises
```java
System.out.println("a,b,,".split(",").length + " " + ",a".split(",").length + " " + "a.b".split(".").length);
```
**Output:** `2 2 0`  
**Why:** Trailing empty strings are removed (2); a leading empty string is kept (2); `.` is a regex matching everything, so all tokens are empty and removed (0).

### Q48. substring and charAt
```java
String s = "interview";
System.out.println(s.substring(2, 5) + s.charAt(s.length() - 1) + s.indexOf("view"));
```
**Output:** `terw5`  
**Why:** `substring(2, 5)` = "ter" (end exclusive), the last char is 'w', and "view" starts at index 5.

### Q49. Lambda captures a value, not a variable
```java
List<Supplier<Integer>> list = new ArrayList<>();
for (int i = 0; i < 3; i++) { int j = i; list.add(() -> j * 10); }
list.forEach(s -> System.out.print(s.get() + " "));
```
**Output:** `0 10 20`  
**Why:** Each iteration declares a new effectively final `j`; every lambda captures its own value.

### Q50. Optional.orElse is eager
```java
String v = Optional.of("x").orElse(compute());   // compute() prints "computed"
System.out.println(v);
```
**Output:** `computed x`  
**Why:** `orElse`'s argument is evaluated before the call, even when the Optional has a value; use `orElseGet(supplier)`.

➡️ Next: [28 — Coding Problems](28-Coding-Problems.md)

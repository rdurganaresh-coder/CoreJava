# 04 — Strings in Depth: String, StringBuilder, StringBuffer, the Pool, Internals

## 1. Why `String` is immutable

```java
public final class String implements Serializable, Comparable<String>, CharSequence, Constable, ConstantDesc {
    @Stable private final byte[] value;   // JDK 9+: bytes (compact strings), was char[]
    private final byte coder;             // 0 = LATIN1 (1 byte/char), 1 = UTF16 (2 bytes/char)
    private int hash;                     // cached hashCode, 0 = not yet computed
    private boolean hashIsZero;           // JDK 13: distinguishes "hash is really 0"
}
```

Immutability gives:
1. **String pool / sharing**: literals can be shared safely.
2. **Security**: file paths, class names, URLs and database credentials can't change after validation (no time-of-check/time-of-use bugs).
3. **Thread safety**: no synchronisation needed.
4. **Hash caching**: perfect `HashMap` keys; `hashCode` is computed once.
5. **Class loading** relies on immutable names.

The class is `final` so no subclass can break the contract.

## 2. Compact strings (JDK 9, JEP 254)
If every char fits in ISO-8859-1 (Latin-1), the string is stored at **1 byte per char** (`coder = LATIN1`), otherwise 2 bytes (UTF16). Most strings in typical apps are Latin-1, so this roughly halves `String` memory. Methods dispatch on `coder` to `StringLatin1` or `StringUTF16` helpers.

## 3. The String Constant Pool

```
        Stack                       Heap
   ┌──────────────┐   ┌──────────────────────────────────────────┐
   │ s1 ──────────┼──►│ String pool (StringTable hashtable)        │
   │ s2 ──────────┼──►│   "java" ◄────────────────────────────┐   │
   │ s3 ──────────┼─┐ │                                        │   │
   │ s4 ──────────┼─┼►│   (intern() of s3 returns the pool copy)┘   │
   └──────────────┘ └►│ new String("java")  — separate object      │
                      └──────────────────────────────────────────┘
String s1 = "java";                // pool
String s2 = "java";                // same pool object: s1 == s2 → true
String s3 = new String("java");    // new heap object (the literal "java" is in the pool too)
String s4 = s3.intern();           // pool copy: s4 == s1 → true, s3 == s1 → false
```

* The pool is in the **heap** since JDK 7 (it was in PermGen), so it's garbage-collected. Size: `-XX:StringTableSize`.
* `new String("java")` creates **one or two objects**: the heap object, plus the pool literal if it isn't already there (the literal is created when the class constant is resolved).
* **Compile-time constant folding**: `"ja" + "va"` is folded to `"java"` by javac → `== "java"` is **true**. With `final String a = "ja"; a + "va"` it's also folded (a constant variable). With a non-final variable, the concatenation happens at run time and produces a **new** object → `==` is false.
* Use `equals` for content, never `==`.
* G1 **string deduplication** (`-XX:+UseStringDeduplication`) makes duplicate strings share one `byte[]` (not the same String object).

## 4. String concatenation internals
| Version | `a + b + c` compiles to |
|---|---|
| ≤ JDK 8 | `new StringBuilder().append(a).append(b).append(c).toString()` |
| JDK 9+ (JEP 280) | `invokedynamic makeConcatWithConstants("\u0001\u0001\u0001")`: `StringConcatFactory` generates an optimal strategy (exact size computation, a single allocation) at run time |

In a **loop**, `s += x` still creates a new String each iteration: O(n²) copying. Use `StringBuilder` explicitly (or `String.join`, `Collectors.joining`).

## 5. Every `String` method (grouped)

**Creation:** `new String()`, `String(char[])`, `String(char[], offset, count)`, `String(byte[], Charset)`, `String(byte[], offset, len, Charset)`, `String(int[] codePoints, offset, count)`, `String(StringBuilder)`, `String.valueOf(any)` (`valueOf(null char[])` throws an NPE; `valueOf((Object) null)` → `"null"`), `copyValueOf(char[])`, `String.format(fmt, args…)`, `"…".formatted(args…)` (JDK 15), `String.join(delim, elements…)`, `"ab".repeat(3)` (JDK 11).

**Inspection:** `length()`, `isEmpty()`, `isBlank()` (JDK 11: whitespace only), `charAt(i)` (`StringIndexOutOfBoundsException`), `codePointAt`, `codePointBefore`, `codePointCount`, `offsetByCodePoints`, `chars()` (IntStream of chars), `codePoints()`.

**Comparison:** `equals`, `equalsIgnoreCase`, `compareTo` (lexicographic by UTF-16 unit: returns the difference of the first mismatching chars, or of the lengths), `compareToIgnoreCase`, `contentEquals(CharSequence)`, `regionMatches(…)`, `startsWith(prefix[, offset])`, `endsWith`, `matches(regex)`, `String.CASE_INSENSITIVE_ORDER`.

**Searching:** `indexOf(char|String[, from])`, `indexOf(ch, from, to)` (JDK 21), `lastIndexOf(…)`, `contains(CharSequence)`.

**Extraction:** `substring(begin[, end])` (end exclusive; since JDK 7u6 it **copies**: earlier versions shared the char array and could leak memory), `subSequence`, `split(regex[, limit])` (trailing empty strings removed when limit = 0; `"a,b,,".split(",")` → `[a, b]`; a single-char non-regex delimiter uses a fast path), `splitWithDelimiters(regex, limit)` (JDK 21), `toCharArray()`, `getChars(…)`, `getBytes([charset])`, `lines()` (JDK 11).

**Transformation (each returns a new String):** `toUpperCase()`, `toLowerCase()` (locale-sensitive! Turkish `"TITLE".toLowerCase()` → "tıtle": use `Locale.ROOT` for machine strings), `trim()` (removes chars ≤ U+0020), `strip()`, `stripLeading()`, `stripTrailing()` (JDK 11: Unicode-aware whitespace), `replace(char, char)`, `replace(CharSequence, CharSequence)` (literal, all occurrences), `replaceAll(regex, repl)`, `replaceFirst(regex, repl)`, `concat(s)`, `indent(n)` (JDK 12), `stripIndent()`, `translateEscapes()` (JDK 15), `transform(Function)` (JDK 12), `intern()`.

**Misc:** `hashCode()` = `s[0]*31^(n-1) + … + s[n-1]` (31 is an odd prime; `31*h == (h<<5) - h`), `toString()` (returns `this`), `describeConstable()`, `resolveConstantDesc()`.

Trap: `"Aa".hashCode() == "BB".hashCode()` (2112): collisions are easy to construct.

## 6. StringBuilder vs StringBuffer

| | `String` | `StringBuilder` (JDK 5) | `StringBuffer` (1.0) |
|---|---|---|---|
| Mutable | no | yes | yes |
| Thread-safe | yes (immutable) | **no** | yes (`synchronized` methods) |
| Speed | — | fastest | slower (uncontended locks are cheap today, but still slower) |
| `equals` | content | **identity** (not overridden!) | identity |
| Use | values, keys | building strings in one thread | legacy |

Both extend `AbstractStringBuilder`: `byte[] value`, `byte coder`, `int count`.

**Growth:** the default capacity is 16; `new StringBuilder(str)` gets `str.length() + 16`. When full: `newCapacity = oldCapacity * 2 + 2` (via `ArraysSupport.newLength`), or exactly the required length if that's larger. Pre-size with `new StringBuilder(expected)` in hot code.

**Methods:** `append(any)` (overloaded for every primitive, `char[]`, `CharSequence`, `Object`; `append((String) null)` appends `"null"`), `insert(offset, any)`, `delete(start, end)`, `deleteCharAt`, `replace(start, end, str)`, `reverse()` (handles surrogate pairs correctly), `setCharAt`, `setLength` (truncates or pads with `\0`), `charAt`, `indexOf`, `lastIndexOf`, `substring`, `length`, `capacity`, `ensureCapacity`, `trimToSize`, `compareTo` (JDK 11), `repeat(cp|CharSequence, count)` (JDK 21), `chars`, `codePoints`, `toString` (copies the bytes into a new String).

`src/custom/MyStringBuilder.java` implements this with a growth trace.

## 7. Text blocks (JDK 15, JEP 378)
```java
String json = """
    {
      "name": "Ravi",
      "age": 30
    }
    """;       // the closing delimiter's position sets the indentation to strip
```
* Incidental indentation is removed (the algorithm uses the minimum indentation including the closing `"""`).
* Line endings are normalised to `\n`; trailing spaces are stripped.
* Escapes: `\` at end of line = no newline; `\s` = a single space (keeps trailing spaces).
* The result is an ordinary `String` (interned like other literals).
* String templates (`STR."…"`) were previewed in JDK 21–22 and then **withdrawn** in JDK 23; they aren't in Java.

## 8. Unicode correctness
```java
String s = "a😀b";
s.length()                    // 4  (😀 = 2 UTF-16 code units)
s.codePointCount(0, s.length()) // 3
new StringBuilder(s).reverse() // "b😀a" (surrogates kept together)
```
To iterate "characters", use `codePoints()`; for user-perceived characters (grapheme clusters such as 👍🏽 or é as e + ◌́), use `BreakIterator` or `\X` in regex; normalise with `java.text.Normalizer` before comparing.

## 9. Formatting cheat sheet
`%d` int, `%5d` width, `%-5d` left-align, `%05d` zero-pad, `%,d` grouping, `%x` hex, `%o` octal, `%e` scientific, `%.2f` 2 decimals, `%s` string (`%S` uppercase), `%c` char, `%b` boolean, `%n` platform newline, `%%` percent, `%1$s` argument index, `%h` hash. Use `String.format(Locale.ROOT, …)` for machine-readable output. `HexFormat` (JDK 17) for hex conversion.

## 10. Regex essentials (`java.util.regex`)
```java
Pattern p = Pattern.compile("(?<user>\\w+)@(?<host>[\\w.]+)");   // compile once, reuse (thread-safe)
Matcher m = p.matcher(text);                                     // Matcher is NOT thread-safe
while (m.find()) System.out.println(m.group("user") + " at " + m.group("host"));
```
`String.matches`, `replaceAll` and `split` recompile the pattern on every call (except the single-char fast path): precompile in hot loops. Beware catastrophic backtracking (`(a+)+b`): use possessive quantifiers `a++` or atomic groups `(?>…)`.

## 11. Interview questions
1. **How many objects does `String s = new String("hello");` create?** Up to two: the pool literal (if it doesn't exist yet) and the heap object.
2. **Why is `char[]` preferred over `String` for passwords?** It can be wiped (`Arrays.fill`) after use; a String stays in memory until GC and may be interned or logged.
3. **What does `intern()` do?** It returns the canonical pool instance, adding this string if absent.
4. **Is `String` thread-safe? Is `StringBuilder`?** Yes (immutable). No.
5. **Why is `String.hashCode` cached but `equals` isn't?** The hash is a pure function of immutable content, used often by hash maps; equality depends on the other operand.
6. **`s1.equals(s2)` vs `s1 == s2` vs `s1.compareTo(s2) == 0`?** Content; identity; lexicographic order equal (same as equals for String).
7. **What's printed by `System.out.println(null + "a")`?** `nulla`: one operand is a String, so this is string concatenation, and `null` converts to `"null"`. (But `System.out.println(null)` alone doesn't compile: it's ambiguous between `println(char[])` and `println(String)`.)
8. **Why did `substring` change in 7u6?** The old version shared the backing array (offset + count), so a tiny substring could keep a huge array alive. Now it copies.

▶ Run: [`src/demos/StringsDemo.java`](../src/main/java/com/javaprep/strings/StringsDemo.java) · [`src/custom/MyString.java`](../src/main/java/com/javaprep/strings/MyString.java) · [`src/custom/MyStringBuilder.java`](../src/main/java/com/javaprep/strings/MyStringBuilder.java) · [`src/solutions/StringProblems.java`](../src/main/java/com/javaprep/strings/StringProblems.java)

➡️ Next: [05 — OOP: Classes & Objects](../../04-oop/notes/05-OOP-Classes-Objects.md)

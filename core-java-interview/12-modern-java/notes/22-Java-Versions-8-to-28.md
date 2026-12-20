# 22 — Java 8 → 28: Every Important Feature by Version

> As of December 2026 the latest release is **JDK 27** (GA 15 September 2026); the latest LTS is **JDK 25** (September 2025). LTS releases: 8, 11, 17, 21, 25. A new feature release ships every March and September; JDK 28 is due in March 2027.

```mermaid
timeline
    title Java releases
    8 (2014 LTS) : lambdas, streams, Optional, java.time, default methods, CompletableFuture
    9 (2017) : modules (JPMS), jshell, List.of, private interface methods, Flow, VarHandle
    10 : var
    11 (2018 LTS) : HttpClient, String.isBlank/strip/lines/repeat, single-file launch, ZGC exp.
    14 : switch expressions, helpful NPEs
    15 : text blocks, hidden classes, ZGC/Shenandoah production
    16 : records, instanceof patterns, Stream.toList, strong encapsulation default
    17 (2021 LTS) : sealed classes, strong encapsulation, new macOS pipeline
    18 : UTF-8 default, simple web server, finalization deprecated for removal
    21 (2023 LTS) : virtual threads, pattern switch, record patterns, sequenced collections, generational ZGC
    22 : unnamed variables, FFM API, multi-file source launch
    23 : markdown doc comments, generational ZGC default
    24 : stream gatherers, class-file API, sync without pinning, AOT class loading
    25 (2025 LTS) : compact source files + instance main, module imports, flexible constructor bodies, ScopedValue, compact headers product
    26 : HTTP/3, Applet API removed, final-field mutation warnings, AOT object caching any GC
    27 (latest) : compact headers default, G1 default everywhere, post-quantum TLS
    28 (Mar 2027) : structured concurrency final, Valhalla value classes preview expected
```

## Java 8 (2014, LTS) — the biggest release ever
Lambdas and method references, `java.util.function`, Streams, `Optional`, default and static interface methods, `java.time`, `CompletableFuture`, the new `ConcurrentHashMap`, `StampedLock`, `LongAdder`, Nashorn (later removed in 15), metaspace replaces PermGen, `Base64`, `String.join`, repeatable and type annotations, `Map.getOrDefault/putIfAbsent/compute/merge/forEach`, `Collection.removeIf`, `Arrays.parallelSort`.

## Java 9 (2017)
**JPMS modules** (`module-info.java`), `jshell`, `List.of`/`Set.of`/`Map.of` immutable factories, private interface methods, `Optional.ifPresentOrElse/or/stream`, `Stream.takeWhile/dropWhile/ofNullable/iterate(seed, hasNext, next)`, `Collectors.filtering/flatMapping`, `Flow` (reactive streams), `VarHandle`, the `ProcessHandle` API, compact strings, G1 as default GC, `InputStream.transferTo`, multi-release JARs, `@Deprecated(forRemoval)`, try-with-resources on effectively final variables, the diamond with anonymous classes, `StackWalker`.

## Java 10
`var` for local variables, `List.copyOf`/`Set.copyOf`/`Map.copyOf`, `Collectors.toUnmodifiableList`, `Optional.orElseThrow()`, container awareness (cgroups), application CDS.

## Java 11 (2018, LTS)
Standard `java.net.http.HttpClient` (HTTP/2, async), `String.isBlank/strip/stripLeading/stripTrailing/lines/repeat`, `Files.readString/writeString`, `Predicate.not`, `var` in lambda parameters, single-file source launch (`java Hello.java`), nestmates, `Optional.isEmpty`, `Collection.toArray(IntFunction)`, Epsilon GC, ZGC (experimental), Flight Recorder open-sourced. Removed: Java EE and CORBA modules, JavaFX from the JDK.

## Java 12–13
12: switch expressions (preview), `Collectors.teeing`, `String.indent/transform`, `CompactNumberFormat`, `Files.mismatch`, Shenandoah. 13: text blocks (preview), a reimplemented legacy socket API.

## Java 14
**Switch expressions final**, **helpful NullPointerExceptions**, records (preview), `instanceof` patterns (preview), JFR event streaming.

## Java 15
**Text blocks final**, **hidden classes** (used for lambdas), sealed classes (preview), ZGC and Shenandoah production-ready, `String.formatted`, `stripIndent`, `translateEscapes`; Nashorn removed; biased locking disabled.

## Java 16
**Records final**, **`instanceof` pattern matching final**, `Stream.toList()`, `Stream.mapMulti`, strong encapsulation of JDK internals by default, Unix-domain socket channels, `jpackage`, static members in inner classes, warnings for synchronizing on value-based classes.

## Java 17 (2021, LTS)
**Sealed classes final**, strong encapsulation without the escape hatch (`--illegal-access` removed), `RandomGenerator` API, context-specific deserialization filters, `strictfp` semantics restored everywhere, pattern switch (preview), Applet API and Security Manager deprecated for removal, new macOS rendering pipeline.

## Java 18–20
18: **UTF-8 by default**, `jwebserver` (simple web server), `@snippet` in Javadoc, finalization deprecated for removal, core reflection reimplemented on method handles. 19: virtual threads (preview), structured concurrency (incubator), record patterns (preview), FFM (preview). 20: scoped values (incubator), more previews.

## Java 21 (2023, LTS)
**Virtual threads final**, **pattern matching for switch final**, **record patterns final**, **sequenced collections** (`SequencedCollection.getFirst/getLast/reversed`, `addFirst/addLast`), generational ZGC, the key encapsulation mechanism API, `String.indexOf(ch, from, to)`, `StringBuilder.repeat`, `Character.isEmoji`, `Math.clamp`. Previews: string templates (later withdrawn), unnamed patterns, unnamed classes and instance main, structured concurrency, scoped values.

## Java 22
**Unnamed variables and patterns `_` final**, **Foreign Function & Memory API final** (Panama), multi-file source-code programs, statements before `super()` (preview), stream gatherers (preview), class-file API (preview).

## Java 23
**Markdown documentation comments** (`///`), ZGC generational mode by default, primitive types in patterns (preview), module import declarations (preview); string templates removed from previews.

## Java 24
**Stream gatherers final** (`Stream.gather`, `Gatherers.windowFixed/windowSliding/fold/scan/mapConcurrent`), **class-file API final**, **synchronized without pinning virtual threads**, **AOT class loading and linking** (Leyden), quantum-resistant ML-KEM and ML-DSA, Security Manager permanently disabled, 32-bit x86 port deprecated, warnings for `sun.misc.Unsafe` memory access methods.

## Java 25 (2025, LTS)
**Compact source files and instance `main` methods final** (`void main() { IO.println("hi"); }`), **module import declarations final** (`import module java.base;`), **flexible constructor bodies final** (statements before `super(...)`), **scoped values final**, **compact object headers** as a product feature, key derivation function API, AOT method profiling, generational Shenandoah; previews: stable values (later lazy constants), PEM encodings, primitive patterns, structured concurrency.

## Java 26 (March 2026)
HTTP/3 in `HttpClient` (JEP 517), **Applet API removed** (JEP 504), **"prepare to make final mean final"**: warnings when deep reflection mutates final fields (JEP 500), AOT object caching with any GC (JEP 516); previews: primitive patterns (4th, JEP 530), lazy constants (2nd), structured concurrency (6th), PEM encodings (2nd); Vector API (11th incubator).

## Java 27 (September 2026, current)
Nine JEPs; nothing graduated from preview. Final: **compact object headers on by default** (smaller objects, better cache use), **G1 is the default GC in all environments** (previously Serial on small machines), **post-quantum hybrid key exchange for TLS 1.3** (JEP 527), JFR redaction of sensitive values. Previews continue: structured concurrency (7th; `join()` failures become `ExecutionException`), lazy constants (3rd), primitive patterns; Vector API (12th incubator).

## Java 28 (due March 2027)
Structured concurrency final (JEP 543); the first Valhalla features (value classes and objects, JEP 401) are expected to arrive as a preview.

## Which version should a project use?
The latest LTS (25) for most production systems; 21 is the minimum that gives virtual threads, records, sealed types and pattern switch. Spring Boot 3 requires Java 17 or later.

## Interview questions
1. **Top features of Java 8 / 11 / 17 / 21 / 25?** See the headings above.
2. **Why move from 8 to 17 or 21?** Performance (GC improvements, compact strings), records, sealed types, pattern matching, text blocks, virtual threads, security updates, framework baselines (Spring Boot 3 needs 17).
3. **What's the difference between preview, incubator and final features?** Preview: fully specified but may change, needs `--enable-preview`. Incubator: a non-final API in a `jdk.incubator.*` module. Final: permanent.
4. **What did Java 21 deliver for concurrency?** Virtual threads (final), with structured concurrency and scoped values in preview (scoped values final in 25, structured concurrency final in 28).

➡️ Next module: [13 — Memory Management & GC](../../13-memory-gc-classloading/notes/23-Memory-Management-GC.md)

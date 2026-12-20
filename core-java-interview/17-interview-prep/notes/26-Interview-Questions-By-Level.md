# 26 — Core Java Interview Questions by Experience Level (Fresher → 10+ Years)

Each answer is the short version to say out loud; the linked chapter has the depth (and code that proves it). Collections and concurrency have their own dedicated question banks: [`14-collections/notes`](../../14-collections/README.md) (chapters 16–19) and [`15-concurrency/notes/19`](../../15-concurrency/notes/19-Interview-Questions.md) / [`20`](../../15-concurrency/notes/20-Senior-10-Plus-Years.md).

**Levels:** [L1 Fresher (0–2 yrs)](#level-1--fresher-02-years) · [L2 Developer (2–5)](#level-2--developer-25-years) · [L3 Senior (5–8)](#level-3--senior-58-years) · [L4 Lead / Architect (10+)](#level-4--lead--architect-10-years) · [How to answer](#how-to-answer-at-each-level)

---

## Level 1 — Fresher (0–2 years)

**JVM and basics**
1. **JDK vs JRE vs JVM?** JVM runs bytecode; the runtime is JVM + libraries; the JDK adds compiler and tools. → ch 01
2. **Why is Java platform independent?** `javac` produces bytecode that any OS's JVM runs.
3. **Is Java pass-by-value or by reference?** Always by value; for objects the *reference* is copied. → ch 02
4. **Primitive types and default values?** byte, short, int, long, float, double, char, boolean; fields default to 0/false/`\u0000`/null; locals have no default.
5. **What's the size of `char`, and why 2 bytes?** 16-bit UTF-16 code unit (Unicode from the start).
6. **`==` vs `equals()`?** Reference identity vs logical equality (if overridden). → ch 08
7. **Why does `byte b = 10; b = b + 1;` fail but `b += 1` work?** Promotion to int; compound assignment includes a cast. → ch 02
8. **What is `var`?** Local type inference (Java 10); the type is still static.
9. **Difference between `break`, `continue` and labelled break?** Exit loop / next iteration / exit an outer loop.
10. **What's new in switch since Java 14?** Arrow cases, switch expressions with `yield`, pattern matching (21). → ch 03

**Strings**
11. **Why is String immutable?** Pool sharing, security, thread safety, hash caching. → ch 04
12. **String vs StringBuilder vs StringBuffer?** Immutable / mutable unsynchronised / mutable synchronised.
13. **What is the string pool? What does `intern()` do?** A heap table of canonical strings; returns the pooled instance.
14. **How many objects does `new String("a")` create?** Up to two (pool literal + heap object).
15. **How do you reverse a string / check a palindrome / count characters?** → `StringProblems`.

**OOP**
16. **Four pillars of OOP?** Encapsulation, abstraction, inheritance, polymorphism. → ch 05
17. **Overloading vs overriding?** Same name, different parameters, compile-time vs same signature in a subclass, run-time dispatch. → ch 06
18. **Can we override static or private methods?** No: static methods are hidden, private ones aren't inherited.
19. **What is a constructor? Default constructor? Constructor chaining?** Initialises objects; added only if none is written; `this(...)` / `super(...)`.
20. **`this` vs `super`?** Current object vs parent part.
21. **Abstract class vs interface?** State + constructors + single inheritance vs contract + multiple inheritance + default methods. → ch 07
22. **Can an interface have method bodies?** Yes: default, static (8), private (9).
23. **What is `final` for a variable, method and class?** Can't reassign / override / extend.
24. **What is `static`?** Belongs to the class, not instances.
25. **Access modifiers?** private < package-private < protected < public. → ch 05
26. **What is an immutable class? How do you create one?** final class, private final fields, no setters, defensive copies, or a record. → `ImmutableClassDesign`

**Exceptions**
27. **Checked vs unchecked exceptions?** Compiler-enforced vs `RuntimeException`/`Error`. → ch 11
28. **`throw` vs `throws`?** Throw an instance vs declare.
29. **Does finally always run?** Yes, except `System.exit`, JVM crash, killed process, infinite loop in try.
30. **What's try-with-resources?** Auto-closes `AutoCloseable` resources in reverse order, suppressing close failures.
31. **`final`, `finally`, `finalize`?** Modifier / cleanup block / deprecated GC hook.

**Wrappers and collections basics**
32. **What is autoboxing? Any traps?** Automatic primitive ↔ wrapper conversion; NPE on null, `==` on cached values. → ch 10
33. **Why does `Integer a=128, b=128; a==b` give false?** Cache is −128…127.
34. **ArrayList vs LinkedList? Array vs ArrayList?** → collections module ch 02–03.
35. **HashMap basics: null keys, ordering?** One null key, no order guarantee. → collections ch 08

**Java 8 basics**
36. **What is a lambda? A functional interface?** An anonymous function; an interface with one abstract method. → ch 15
37. **What are streams? map vs filter? What is Optional?** Lazy pipelines over data; transform vs select; a container for maybe-a-value. → ch 16–17
38. **Default methods: why were they added?** To evolve interfaces (e.g. `Collection.stream`) without breaking implementations.

---

## Level 2 — Developer (2–5 years)

**OOP depth**
1. **Explain the equals/hashCode contract and what breaks without it.** Equal objects need equal hashes; otherwise HashSet/HashMap lookups fail. → ch 08, `EqualsHashCodeContract`
2. **`instanceof` vs `getClass()` in equals?** Liskov-friendly but symmetry risk vs strict type equality.
3. **What's object initialisation order with inheritance?** Static parent → static child → parent instance init + constructor → child. → `OopInitOrderDemo`
4. **Why not call overridable methods in a constructor?** The subclass override runs before subclass fields are initialised.
5. **Covariant return types?** An override may return a subtype; implemented with a bridge method.
6. **Composition vs inheritance; fragile base class?** Inheritance depends on parent internals (self-use); prefer delegation. → `PolymorphismDemo`
7. **Static nested vs inner class? Why can inner classes leak?** No outer reference vs implicit `Outer.this`. → ch 09
8. **Diamond problem with default methods?** Class wins; more specific interface wins; else override and pick with `X.super.m()`.
9. **Shallow vs deep copy; why is `clone()` discouraged?** → ch 08, `DeepCopyStrategies`
10. **What are sealed classes and why use them?** Closed hierarchies, exhaustive pattern switches. → ch 07, 18

**Strings and numbers**
11. **How is `+` compiled in a loop, and why is it slow?** A new String per iteration (O(n²)); use StringBuilder. JDK 9+ uses `invokedynamic` for single expressions.
12. **What are compact strings?** Latin-1 strings stored at 1 byte/char (JDK 9).
13. **Why use BigDecimal for money; what are its traps?** Exact decimals; construct from String; equals includes scale. → ch 10
14. **Why does `0.1 + 0.2 != 0.3`?** Binary floating point can't represent 0.1 exactly.

**Exceptions**
15. **What happens if finally has a return?** It overrides the try's return and swallows exceptions.
16. **What are suppressed exceptions?** Close failures attached to the primary exception in try-with-resources.
17. **How do you design a custom exception hierarchy?** Unchecked base with error codes, data-carrying subclasses, translation at boundaries, one central handler. → `BankingExceptionHierarchy`
18. **Why are exceptions expensive?** `fillInStackTrace`; disable for control-flow exceptions or avoid them.

**Generics**
19. **What is type erasure? What can't you do because of it?** → ch 12 (no `new T()`, no generic arrays, no `instanceof List<String>`).
20. **Explain PECS.** `? extends` to read (producer), `? super` to write (consumer).
21. **`List<?>` vs `List<Object>` vs raw `List`?**
22. **What's a bridge method?**
23. **How does Jackson know `List<String>` at run time?** Generic signatures in class files + super type tokens.

**Functional and streams**
24. **How are lambdas implemented?** `invokedynamic` + `LambdaMetafactory` → hidden class. → ch 15, `MyLambdaFactory`
25. **Four kinds of method references?**
26. **Why must captured variables be effectively final?**
27. **Intermediate vs terminal; lazy evaluation; short-circuiting.** → ch 16, `MyStream`
28. **`map` vs `flatMap`; `findFirst` vs `findAny`; `toList()` vs `collect(toList())`.**
29. **groupingBy / partitioningBy / toMap duplicate keys.** → `StreamsDemo`, `StreamProblems`
30. **When are parallel streams a bad idea?** Small data, I/O, shared state, ordered ops, common-pool contention.
31. **`orElse` vs `orElseGet`.** Eager vs lazy.

**Enums, annotations, reflection**
32. **Why is an enum the best singleton?** Serialization- and reflection-safe. → ch 13
33. **EnumMap/EnumSet internals?** Array by ordinal / bit vector.
34. **Annotation retention policies?** SOURCE, CLASS, RUNTIME. → ch 14
35. **What can reflection do, and what does it cost?**
36. **JDK dynamic proxy vs CGLIB; how does `@Transactional` work?** → `MyAopProxy`

**Java versions and APIs**
37. **Key features in Java 8, 11, 17, 21?** → ch 22
38. **Records: what do you get, what can't you do?** → ch 18
39. **What's wrong with `java.util.Date`/`SimpleDateFormat`?** Mutable, not thread-safe. → ch 21
40. **LocalDateTime vs ZonedDateTime vs Instant?**
41. **Byte vs character streams; why buffer?** → ch 19
42. **What does `transient` do? Is a constructor called on deserialization?** → ch 20

---

## Level 3 — Senior (5–8 years)

**JVM internals**
1. **Walk through what happens from `javac` to machine code.** Bytecode → class loading (load/link/init) → interpreter → C1 → C2 with profiles → deoptimisation. → ch 01
2. **Explain the runtime data areas and which errors each produces.** Heap/OOM, metaspace/OOM, stack/SOE, direct memory. → ch 01
3. **What are `invokedynamic` and the five invoke instructions?**
4. **What JIT optimisations matter most?** Inlining, escape analysis, devirtualisation, lock elision, intrinsics.
5. **Explain class loader delegation and class identity.** → ch 24, `MyClassLoader`
6. **When is a class initialised? Is it thread-safe? What's the holder idiom?**
7. **`ClassNotFoundException` vs `NoClassDefFoundError` (including the static-initialiser case).**
8. **How do modules change reflection (exports vs opens)?** → ch 24

**Memory and GC**
9. **How does GC decide liveness?** Reachability from roots; cycles are fine. → ch 23
10. **Explain generational GC, TLABs, card tables.** → `MyMiniGC`
11. **Compare G1, ZGC, Parallel. Which would you pick and why?**
12. **Soft vs weak vs phantom references; Cleaner vs finalize.** → `ReferencesGcDemo`
13. **Give five real memory leaks in Java and how you'd find them.** Static caches, listeners, ThreadLocal, inner classes, class loaders; heap dump → MAT dominator tree. → `MemoryLeaksDemo`
14. **What does `-XX:+HeapDumpOnOutOfMemoryError` do, and what else would you enable in production?** GC logs, JFR, container-aware heap sizing.
15. **Why might a log show NPEs without stack traces?** `OmitStackTraceInFastThrow`.

**Design and API quality**
16. **How do you design an immutable value type with validation?** Record + compact constructor + defensive copies.
17. **Builder vs static factory vs constructor?** → `CreationalPatterns`
18. **Thread-safe singleton options and their trade-offs (DCL needs volatile).**
19. **When would you use the Visitor pattern vs sealed types + pattern matching?** → ch 18, 25
20. **Explain SOLID with a refactoring you did.**
21. **How do you make a class safe to extend, or prevent extension?** Document self-use or make it final; sealed.
22. **Checked exceptions: your policy for a large codebase?**

**Performance**
23. **Autoboxing costs; primitive streams; collection sizing.**
24. **String concatenation, regex precompilation, `String.format` costs in hot paths.**
25. **How would you benchmark a method correctly?** JMH (warm-up, forks, dead-code elimination, blackholes).
26. **Reflection vs MethodHandles vs code generation.**
27. **Why is `HashMap` with a constant hashCode slow, and why does Java 8 mitigate it?** Treeification. → collections ch 20

**Concurrency essentials expected at this level** (details in module 15)
28. **JMM: happens-before, volatile, safe publication.**
29. **synchronized vs ReentrantLock vs StampedLock.**
30. **ThreadPoolExecutor parameters, sizing, rejection.**
31. **CompletableFuture composition and which thread runs callbacks.**
32. **ConcurrentHashMap internals; why `computeIfAbsent` can block other keys.**
33. **Virtual threads: when they help, pinning.**

**Serialization and I/O**
34. **Why is Java deserialization dangerous; how do you mitigate?** Gadget chains; filters (JEP 290), allow-lists, JSON. → ch 20
35. **How do you process a 20 GB file?** Streaming, channels, memory-mapped chunks, bounded memory. → `FileProblems`

---

## Level 4 — Lead / Architect (10+ years)

**JVM and production operations**
1. **A service's p99 latency spikes every few minutes. How do you investigate?** Correlate with GC logs (pauses, to-space exhausted, humongous allocations), JFR (allocation profiling, safepoints, lock contention), thread dumps; check container CPU throttling; fix allocation hot spots or move to ZGC; size the heap and regions.
2. **The heap grows until OOM after each deployment. Walk through the diagnosis.** Heap dump at OOM → dominator tree → path to GC roots; look for class-loader leaks (redeploy), ThreadLocals, static caches; reproduce with load tests; add `-XX:+HeapDumpOnOutOfMemoryError` and alerts on old-gen occupancy after GC.
3. **How do you size a JVM in Kubernetes?** `MaxRAMPercentage` (≈ 70–75%) leaving room for metaspace, threads, direct buffers and the code cache; requests = limits for CPU-sensitive services; watch CPU throttling (it affects GC threads); `-XX:ActiveProcessorCount` if needed; consider CDS/AOT cache for startup.
4. **When would you choose ZGC over G1, and what does it cost?** Latency SLOs below ~10 ms or very large heaps; costs: more CPU and memory headroom (barriers, concurrent work).
5. **What is a safepoint and how can it cause latency?** All threads must reach a safepoint for STW operations; long counted loops or large array copies delay time-to-safepoint (`-Xlog:safepoint`).
6. **How would you cut startup time for a fleet of Java services?** AppCDS / AOT cache (JDK 24–26 Leyden features), lazy initialisation, fewer reflection-heavy frameworks, GraalVM native image where the closed-world assumption holds.
7. **How do you roll out a JDK upgrade (e.g. 17 → 21 → 25) across 200 services?** `jdeps` and `--illegal-access` findings, a dependency upgrade matrix, compile with `--release`, run tests on both versions, canary with GC/latency dashboards, check removed APIs (Security Manager, finalization, Applet), JFR comparisons, roll forward gradually.

**Architecture and design**
8. **Design a pluggable rules engine where business teams add rules without redeploying.** Rule interface + `ServiceLoader` or class loaders per plugin version, sandboxing, versioned contracts, hot reload via new class loaders, metrics per rule; or a DSL (interpreter pattern) instead of code plugins.
9. **How would you design an in-process cache for a high-traffic service?** Caffeine (W-TinyLFU), bounded size, TTL, single-flight loading, metrics, invalidation strategy, memory accounting; avoid soft-reference caches.
10. **Monolith to microservices: what are the Java-specific concerns?** Startup time and memory per service, shared libraries and versioning, serialization contracts (no Java serialization), observability (JFR, OpenTelemetry), resilience patterns, virtual threads for I/O.
11. **How do you enforce architecture rules in a large Java codebase?** Modules or package-private boundaries, ArchUnit tests, sealed hierarchies, Error Prone / SpotBugs, API reviews, `@Beta` annotations.
12. **When are records and sealed types the right modelling tool, and when not?** Great for immutable data and closed alternatives (messages, events, ASTs, DTOs); not for JPA entities or extensible plugin hierarchies.
13. **How do you design APIs that can evolve without breaking clients?** Interfaces with default methods, static factories, immutable value types, `Optional` returns, no exposed mutable state, versioned packages, deprecation policy (`@Deprecated(forRemoval)`).
14. **Reflection-heavy frameworks vs compile-time generation: trade-offs?** Flexibility vs startup, memory, native-image compatibility and debuggability (Spring vs Micronaut/Quarkus/Dagger).
15. **How would you design idempotent, exactly-once-effect processing in Java consumers?** Idempotency keys + unique constraints or an outbox/inbox table; at-least-once delivery with dedup; transactional boundaries.

**Code quality and team leadership**
16. **What's in your code review checklist for core Java?** equals/hashCode, immutability, resource handling, exception policy, null handling (Optional at boundaries), thread safety, allocation in hot paths, logging without secrets, tests for edge cases.
17. **How do you handle a production incident caused by a library's memory leak?** Mitigate (restart policy, rollback), capture evidence (heap dumps), isolate, patch or replace, add regression tests and monitoring, write a blameless post-mortem.
18. **How do you choose between Java versions and LTS strategy for an organisation?** Latest LTS (25) by default, quarterly patch updates, test non-LTS releases in CI to catch issues early, vendor support (Oracle, Temurin, Corretto, Zulu).
19. **What's your approach to observability for JVM services?** Metrics (Micrometer: GC, heap, threads, pools), traces (OpenTelemetry), structured logs, continuous profiling (JFR/async-profiler), dashboards by RED/USE methods, alerts on SLOs.
20. **Explain a time you made a trade-off between performance and maintainability.** Structure: context → options measured → decision → result → what you'd change.

**Deep-dive questions architects get**
21. **How does `HashMap` behave under adversarial keys, and how did Java respond?** Collisions → treeified bins (Java 8) give O(log n); String hash randomisation was considered and dropped.
22. **What happens, step by step, when you call `new Order()`?** Class load/init if needed → TLAB bump allocation (or slow path) → header written → fields zeroed → constructor chain → reference published (watch safe publication).
23. **How do lambdas, string concatenation, records and pattern switch all rely on `invokedynamic`?** Bootstrap methods (`LambdaMetafactory`, `StringConcatFactory`, `ObjectMethods`, `SwitchBootstraps`) link call sites at run time, so the JDK can improve strategies without recompiling user code.
24. **What do Valhalla value classes change?** Identity-free objects: flattened arrays and fields, no synchronisation or identity hash, `==` compares state; wrappers can migrate (why `new Integer` is deprecated).
25. **What is "final means final" (JDK 26) and why does it matter?** Deep reflection mutating final fields now warns (later fails), letting the JIT trust finals (constant folding); frameworks must use other mechanisms.
26. **Explain the trade-offs of checked exceptions, null, and Optional in a public API you own.**
27. **How do virtual threads change the design of a typical Spring Boot service?** Thread-per-request with blocking code, semaphores to protect downstream services, revisit ThreadLocal caching and synchronized around I/O (pinning before JDK 24). → module 15

---

## How to answer at each level
| Level | What the interviewer listens for |
|---|---|
| Fresher | correct definitions, a small example, honest "I don't know, but I'd check X" |
| 2–5 years | *why*, not just *what*: pitfalls you hit, the right tool for the job, clean code |
| 5–8 years | internals (how it works), trade-offs, performance reasoning, testing strategy |
| 10+ years | production experience, decisions under constraints, measurable outcomes, influencing teams, knowing when **not** to use a feature |

**Answer structure (any level):** one-line definition → how it works → a pitfall or trade-off → when you'd use it / a real example. Stop there and let them dig.

➡️ Next: [27 — 50 Tricky Outputs](27-Tricky-Outputs.md)

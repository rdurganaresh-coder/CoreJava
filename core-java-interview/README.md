# Core Java — From Basics to 10+ Years: Interview Preparation (Multi-Module Maven Project)

One Maven project, 18 modules, ordered from your first day with Java to architect-level interviews:

* **71 in-depth chapters** with diagrams (Mermaid + ASCII), about 10,000 lines of notes
* **151 runnable programs** that print ✔/✘ checks, so the output proves every claim (real output in each module's `sample-output/`)
* **from-scratch implementations of JDK internals**: String, StringBuilder, BigInteger, Optional, a lazy stream engine, LambdaMetafactory usage, a DI container, an AOP proxy framework, a JSON serializer, a mini JVM, a mini garbage collector, a custom class loader, plus 16 collections (HashMap with treeification…) and 11 concurrency classes (AQS, ThreadPoolExecutor, CompletableFuture, virtual threads…)
* **JUnit 5 tests** that compare those implementations against the JDK on random input
* **interview banks by level**, 50 verified "what's the output?" puzzles (plus 48 concurrency puzzles), coding problems, LLD, and study plans

Targets **Java 21** (the `java.release` property in the parent POM). Features from Java 22–28 are covered in the notes, with the real APIs shown.

---

## 🧭 Learning path

```mermaid
flowchart LR
    subgraph L1["Level 1 · Fresher (0–2 yrs)"]
      M01[01 JVM] --> M02[02 Language basics] --> M03[03 Strings] --> M04[04 OOP] --> M05[05 Wrappers] --> M06[06 Exceptions]
    end
    subgraph L2["Level 2 · Developer (2–5 yrs)"]
      M07[07 Generics] --> M08[08 Enums / Reflection] --> M09[09 Lambdas & Streams] --> M10[10 I/O & Serialization] --> M11[11 Date-Time] --> M12[12 Modern Java 8→28]
    end
    subgraph L3["Level 3 · Senior (5–8 yrs)"]
      M13[13 Memory, GC, Class loading] --> M14[14 Collections] --> M15[15 Concurrency] --> M16[16 Design Patterns]
    end
    subgraph L4["Level 4 · Lead / Architect (10+ yrs)"]
      M17[17 Interview Prep]
    end
    L1 --> L2 --> L3 --> L4
```

| # | Module | Level | Chapters |
|---|---|---|---|
| 00 | [common](00-common/README.md) | — | shared `Check` helper |
| 01 | [jvm-internals](01-jvm-internals/README.md) | L1 | 01 JDK/JRE/JVM, bytecode, memory areas, JIT |
| 02 | [language-basics](02-language-basics/README.md) | L1 | 02 types & operators · 03 control flow & switch |
| 03 | [strings](03-strings/README.md) | L1 | 04 strings in depth |
| 04 | [oop](04-oop/README.md) | L1 | 05 classes & objects · 06 inheritance & polymorphism · 07 interfaces · 08 Object methods · 09 nested classes |
| 05 | [wrappers-numbers](05-wrappers-numbers/README.md) | L1 | 10 wrappers & autoboxing |
| 06 | [exceptions](06-exceptions/README.md) | L1 | 11 exceptions |
| 07 | [generics](07-generics/README.md) | L2 | 12 generics |
| 08 | [enums-annotations-reflection](08-enums-annotations-reflection/README.md) | L2 | 13 enums · 14 annotations & reflection |
| 09 | [functional-streams](09-functional-streams/README.md) | L2 | 15 lambdas · 16 streams · 17 Optional · AllAboutLambdas book examples (6 programs) |
| 10 | [io-nio-serialization](10-io-nio-serialization/README.md) | L2 | 19 I/O & NIO · 20 serialization |
| 11 | [date-time](11-date-time/README.md) | L2 | 21 java.time |
| 12 | [modern-java](12-modern-java/README.md) | L2 | 18 records, sealed, patterns · 22 Java 8 → 28 |
| 13 | [memory-gc-classloading](13-memory-gc-classloading/README.md) | L3 | 23 memory & GC · 24 class loading & modules |
| 14 | [collections](14-collections/README.md) | L3 | 21 chapters: every collection, internals, treeification, interview banks |
| 15 | [concurrency](15-concurrency/README.md) | L3 | 21 chapters: threads → virtual threads & structured concurrency · concurrency-in-practice bug reviews (3 programs) · ported examples (see [PORTED-SOURCES.md](PORTED-SOURCES.md)) |
| 16 | [design-patterns](16-design-patterns/README.md) | L3 | 25 SOLID + 23 GoF patterns, LLD |
| 17 | [interview-prep](17-interview-prep/README.md) | L4 | 26 questions by level · 27 tricky outputs · 28 coding problems · 29 study plan |

**Start here if you're preparing for an interview:** [study plan](17-interview-prep/notes/29-Study-Plan.md) → [questions by level](17-interview-prep/notes/26-Interview-Questions-By-Level.md).

---

## 🚀 Build and run

Requirements: **JDK 21+**, **Maven 3.9+**.

```bash
mvn clean install                      # compile all modules and run every JUnit test
mvn -pl 09-functional-streams test     # one module's tests (after one install, or add -am)

# run any program (after `mvn install -DskipTests` once, so module 'common' is in your local repo)
mvn -q -pl 03-strings exec:java -Dexec.mainClass=com.javaprep.strings.StringsDemo
mvn -q -pl 17-interview-prep exec:java -Dexec.mainClass=com.javaprep.interviewprep.TrickyOutputs
```
Or open the root `pom.xml` in IntelliJ IDEA / Eclipse / VS Code and run any class with a `main` method.

Module 15's `MyVirtualThreads` uses the JDK-internal `Continuation` class; its POM already adds `--add-exports java.base/jdk.internal.vm=ALL-UNNAMED` for compilation and tests (for `exec:java`, set `MAVEN_OPTS` to the same flag).

## 🗂️ Project layout
```
core-java-interview/
├── pom.xml                         ← parent: Java 21, JUnit 5 BOM, plugin versions, module list
├── 00-common/                      ← Check helper (every module depends on it)
├── 01-jvm-internals/
│   ├── pom.xml
│   ├── README.md                   ← chapters, programs, run commands
│   ├── notes/                      ← the chapters (.md with diagrams)
│   ├── src/main/java/com/javaprep/jvminternals/   ← demos, custom implementations, solutions
│   ├── src/test/java/...           ← JUnit 5 tests
│   └── sample-output/              ← real console output of every program
├── … 02 to 16 …
└── 17-interview-prep/
```
Package naming: `com.javaprep.<module>` (modules 14 and 15 use sub-packages `demos`, `custom`, `solutions`, `interview`).

## ✅ How it was verified
Every program was compiled and run on JDK 21 (2-core Linux) and its output saved to `sample-output/`. Every ✘ line in those files is a deliberate demonstration of a bug (lost updates, a deadlock, a data race, a broken singleton), labelled as such. The JUnit tests (16 test classes) compile against the standard JUnit 5 API.

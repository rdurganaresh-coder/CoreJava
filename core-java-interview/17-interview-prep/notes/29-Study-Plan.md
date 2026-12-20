# 29 — Study Plan: From Basics to 10+ Years

Pick the track for your target level. Each day: read the chapter, run its programs (`mvn -q -pl <module> exec:java -Dexec.mainClass=...`), predict the ✔ lines before reading them, then answer that chapter's interview questions out loud.

## Track A — Fresher / 0–2 years (4 weeks)
| Week | Modules | Goal |
|---|---|---|
| 1 | 01 JVM basics, 02 language basics, 03 strings | explain JDK/JRE/JVM, types, operators, String pool; solve all `StringProblems` |
| 2 | 04 OOP (all five chapters), 05 wrappers | OOP pillars, overloading vs overriding, equals/hashCode, immutable class |
| 3 | 06 exceptions, 14 collections ch 01–09 | exception flow, try-with-resources, List/Set/Map basics and HashMap internals |
| 4 | 09 lambdas/streams/Optional, 17 L1 questions + puzzles 1–25 | write streams fluently; mock interview |

## Track B — Developer / 2–5 years (5 weeks)
| Week | Modules | Goal |
|---|---|---|
| 1 | review A quickly; 07 generics | erasure, PECS, bridge methods |
| 2 | 08 enums/annotations/reflection | build the DI container and AOP proxy yourself without looking |
| 3 | 09 (all), `StreamProblems`, 12 modern Java | collectors, laziness, records, sealed types, pattern matching, Java 8→25 features |
| 4 | 10 I/O and serialization, 11 date-time, 14 collections (all) | NIO.2, serialization pitfalls, java.time, collection internals |
| 5 | 15 concurrency ch 01–11, 17 L2 questions + all 50 puzzles | threads, JMM, locks, executors, CompletableFuture |

## Track C — Senior / 5–8 years (5 weeks)
| Week | Modules | Goal |
|---|---|---|
| 1 | 01 (deep), 13 memory/GC/class loading | explain GC algorithms with `MyMiniGC`; diagnose the leaks in `MemoryLeaksDemo` |
| 2 | 15 concurrency ch 05–14, custom implementations | AQS, thread pools, CompletableFuture internals, virtual threads |
| 3 | 14 collections ch 16–20, custom HashMap/ConcurrentHashMap | internals interviews love |
| 4 | 16 design patterns + LLD (`ParkingLotDesign`) | patterns in the JDK; design a system in 45 minutes |
| 5 | 17 L3 questions, coding problems, two mock interviews | breadth + depth under time pressure |

## Track D — Lead / Architect / 10+ years (4 weeks, assumes C)
| Week | Focus | Practise |
|---|---|---|
| 1 | JVM in production: GC selection and tuning, JFR, heap dumps, containers | explain a real incident end-to-end with evidence |
| 2 | Concurrency at scale: module 15 ch 15–21, virtual threads and structured concurrency | redesign a service for virtual threads; pinning, back-pressure |
| 3 | Architecture: API evolution, modules, plugins (`MyClassLoader`), records/sealed modelling, observability | whiteboard 3 designs, defending trade-offs |
| 4 | 17 L4 questions, Java 25–28 roadmap (ch 22), leadership stories (STAR) | two mock interviews focused on judgement and impact |

## Final-week checklist (all levels)
- [ ] I can explain String immutability, the pool, and `==` vs `equals` with an example.
- [ ] I can write equals/hashCode correctly and explain what breaks without them.
- [ ] I can trace object initialisation order and overload resolution by hand.
- [ ] I can explain HashMap put/get, resize and treeification.
- [ ] I can write stream pipelines with groupingBy, partitioningBy, toMap with merge.
- [ ] I can explain type erasure and PECS.
- [ ] I can explain the JMM, volatile, and safe publication; and design a thread-safe class.
- [ ] I can explain GC roots, generations, G1 vs ZGC, and diagnose a leak.
- [ ] I know the headline features of Java 8, 11, 17, 21 and 25, and what's coming in 28.
- [ ] I have three production stories ready (an outage, a performance win, a design decision).

⬅️ Back to the [project README](../../14-collections/README.md)

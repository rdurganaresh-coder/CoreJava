# Java Concurrency & Multithreading: Complete In-Depth Guide

Theory, internals, diagrams, **every method of the key classes**, runnable demos, **from-scratch implementations of the JDK's concurrency library** (each one stress-tested), classic problems with solutions, verified "what's the output?" puzzles, and senior-level interview preparation.

Code targets **Java 21**. Features from JDK 22–28 (scoped values, structured concurrency, the JEP 491 pinning fix) are explained, with the real APIs shown and custom implementations that run on 21.

> Diagrams use **Mermaid** (GitHub, GitLab, IntelliJ, VS Code with a Mermaid extension, Obsidian) plus ASCII art.

---

## 📚 Chapters (study in order)

| # | Chapter | Covers |
|---|---|---|
| 01 | [Fundamentals](notes/01-Fundamentals.md) | process vs thread, concurrency vs parallelism, Amdahl's law, thread states, scheduling, atomicity, visibility and ordering |
| 02 | [The Thread API](notes/02-Thread-API.md) | 6 ways to create threads, **every Thread method**, interrupts in depth, daemons, builders (21), exception handling |
| 03 | [synchronized, Monitors, wait/notify](notes/03-Synchronized-Monitors-Wait-Notify.md) | race conditions, monitor internals (mark word, inflation), wait-in-a-loop, notify vs notifyAll |
| 04 | [Java Memory Model](notes/04-Java-Memory-Model.md) | caches and reordering, **happens-before rules**, volatile, final fields, safe publication, DCL, VarHandle modes |
| 05 | [Locks & Conditions](notes/05-Locks-Conditions.md) | ReentrantLock (every method), fairness, Condition, ReadWriteLock, StampedLock, LockSupport |
| 06 | [AQS Internals](notes/06-AQS-Internals.md) | state + CLH queue, acquire/release flows, shared propagation, cancellation, ConditionObject |
| 07 | [Atomics, CAS, Lock-Free](notes/07-Atomics-CAS-LockFree.md) | every AtomicInteger method, ABA, LongAdder internals, false sharing, Treiber stack, Michael-Scott queue |
| 08 | [Executors & ThreadPoolExecutor](notes/08-Executors-ThreadPoolExecutor.md) | ExecutorService methods, factory traps, **submission algorithm**, `ctl`, Workers, rejection, sizing, scheduling |
| 09 | [Future & CompletableFuture](notes/09-Future-CompletableFuture.md) | FutureTask states, **the full CompletableFuture catalogue**, which thread runs what, internals |
| 10 | [Synchronizers](notes/10-Synchronizers.md) | CountDownLatch, CyclicBarrier, Semaphore, Phaser, Exchanger: every method, with diagrams |
| 11 | [Concurrent Collections](notes/11-Concurrent-Collections.md) | BlockingQueue matrix, producer-consumer, CHM atomic operations, iterator semantics |
| 12 | [Fork/Join & Parallel Streams](notes/12-ForkJoin-Parallel-Streams.md) | work stealing, helping joins, the common pool, parallel stream rules |
| 13 | [ThreadLocal & ScopedValue](notes/13-ThreadLocal-ScopedValue.md) | ThreadLocalMap internals, leaks, InheritableThreadLocal, ScopedValue (final in 25) |
| 14 | [Virtual Threads](notes/14-Virtual-Threads.md) | continuations, carriers, mount/unmount, **pinning** (and its fix in 24), best practices |
| 15 | [Structured Concurrency](notes/15-Structured-Concurrency.md) | StructuredTaskScope, Joiners, cancellation, the JDK 21→28 history (final in 28) |
| 16 | [Concurrency Problems](notes/16-Concurrency-Problems.md) | deadlock (Coffman conditions, detection), livelock, starvation, pool deadlock, debugging toolkit |
| 17 | [Design Patterns](notes/17-Design-Patterns.md) | immutability, balking, two-phase termination, poison pill, active object, memoizer, bulkhead |
| 18 | [Custom Implementations](notes/18-Custom-Implementations.md) | a guide to the 11 from-scratch implementations and what interviewers ask about them |
| 19 | [Interview Questions](notes/19-Interview-Questions.md) | **48 verified tricky outputs** and 90 Q&A (0–8 years) |
| 20 | [Senior / 10+ Years](notes/20-Senior-10-Plus-Years.md) | 66 deep questions: internals, JMM, performance, system design, production incidents, Java 21–28 |
| 21 | [Timeline Java 1.0 → 28](notes/21-Modern-Concurrency-Timeline.md) | every concurrency feature by version |
| — | [concurrency-in-practice review](notes/Concurrency-In-Practice-Review.md) | the three ported examples: every bug, how each is reproduced, and the fixes |
| — | [100-Java-Concurrency-questions, ported](notes/Ported-100-Java-Concurrency-Questions.md) | bounded blocking queue, a minimal thread pool, cache sizes, false sharing: bugs fixed |
| — | [fork-and-join-examples, ported](notes/Ported-Fork-And-Join-Examples.md) | RecursiveTask/Action, Spliterator splitting, CountedCompleter ×3: bugs fixed |

## 💻 Code

```
src/main/java/com/javaprep/concurrency/
├── demos/          ← one runnable file per topic; methods exercised with printed results
│   ThreadBasicsDemo, InterruptDemo, SynchronizedDemo, MemoryModelDemo, LocksDemo, AtomicsDemo,
│   ExecutorsDemo, ScheduledDemo, CompletableFutureDemo, SynchronizersDemo, ForkJoinDemo,
│   ThreadLocalDemo, VirtualThreadsDemo, DeadlockDemo, ConcurrentCollectionsDemo
├── custom/         ← the JDK concurrency library rebuilt from scratch, stress-tested
│   MyAQS (+ ReentrantLock, Semaphore, CountDownLatch, ReadWriteLock, BlockingQueue)
│   MyThreadPoolExecutor   (trace identical to the JDK's ThreadPoolExecutor)
│   MyFutures              (FutureTask + CompletableFuture; 3,000 random pipelines match the JDK)
│   MyLockFree             (Treiber stack, Michael-Scott queue, LongAdder/Striped64)
│   MySpinLocks            (TAS, TTAS, Ticket, CLH, MCS)
│   MyCyclicBarrier, MyThreadLocal, MyForkJoinPool (work stealing + helping joins)
│   MyVirtualThreads       (a mini virtual-thread runtime on the REAL jdk.internal.vm.Continuation)
│   MyStructuredConcurrency (StructuredTaskScope JDK 27 shape + ScopedValue)
│   MyDeadlockDetector     (wait-for graph cycle detection)
├── solutions/      ← classic problems, each self-verifying
│   PrintInOrder, OddEvenPrinter (3 ways), RoundRobinPrinter, FooBarZeroEvenOddH2O,
│   FizzBuzzMultithreaded, DiningPhilosophers (4 strategies), ProducerConsumerVariants (4 ways),
│   ReadersWriters, BankTransfer, ParallelMergeSort, ConcurrentWebCrawler, TokenBucketRateLimiter,
│   ThreadSafeSingletons (6 ways), Memoizer, ParallelMatrixMultiply
├── practice/       ← concurrency-in-practice examples as "find the bug" reviews (original vs fixed)
│   ThreadStatesWalkthrough, PhilosophersReview, ProducerConsumerReview
├── questions100/   ← ported from 100-Java-Concurrency-questions (fixed): BoundedBlockingQueue,
│   PoorManThreadExecutor, Questions100Demo, CacheAndFalseSharing (cache levels, false sharing)
├── forkjoin/       ← ported from fork-and-join-examples (fixed): ForkJoinExamples, one problem six ways
│   (RecursiveTask, RecursiveAction, Spliterator, 3 CountedCompleter styles)
└── interview/
    TrickyOutputs           ← 48 deterministic "what's the output?" puzzles
sample-output/      ← the real console output of every program (Java 21, 2-core machine)
```

### Running (Maven)
```bash
mvn -pl 15-concurrency -am test                                                     # JUnit: every custom implementation's self-checks
mvn -q -pl 15-concurrency exec:java -Dexec.mainClass=com.javaprep.concurrency.demos.<DemoName>
mvn -q -pl 15-concurrency exec:java -Dexec.mainClass=com.javaprep.concurrency.custom.<ClassName>
mvn -q -pl 15-concurrency exec:java -Dexec.mainClass=com.javaprep.concurrency.practice.<ClassName>
```
`MyVirtualThreads` uses `jdk.internal.vm.Continuation`; the module's POM already passes `--add-exports java.base/jdk.internal.vm=ALL-UNNAMED` to javac and surefire. For `exec:java`, export it with `MAVEN_OPTS="--add-exports java.base/jdk.internal.vm=ALL-UNNAMED"`.

---

## 🗺️ The landscape

```mermaid
graph TD
    JMM["Java Memory Model<br/>happens-before, volatile, final"] --> SYNC["synchronized / wait / notify"]
    JMM --> ATOM["Atomics / CAS / VarHandle"]
    ATOM --> AQS["AbstractQueuedSynchronizer<br/>(park/unpark + CLH queue)"]
    AQS --> LOCKS["ReentrantLock, RRWL, Semaphore, CountDownLatch"]
    ATOM --> LF["Lock-free: ConcurrentLinkedQueue, LongAdder, CHM"]
    LOCKS --> COLL["Blocking queues, concurrent collections"]
    COLL --> EXEC["ThreadPoolExecutor / Scheduled / ForkJoinPool"]
    EXEC --> CF["Future / CompletableFuture"]
    EXEC --> VT["Virtual threads (21)"]
    VT --> SC["Structured concurrency (final in 28) + ScopedValue (final in 25)"]
```

## ⚡ Which tool should I use?
```mermaid
flowchart TD
    A[Shared mutable state?] -- no --> Z["Immutable / confined: no sync needed"]
    A -- yes --> B{Single variable?}
    B -- "counter / flag" --> AT["AtomicX / LongAdder / volatile flag"]
    B -- "compound state" --> C{Read-mostly?}
    C -- yes --> RW["copy-on-write + AtomicReference, or RW / Stamped lock"]
    C -- no --> L["synchronized or ReentrantLock (tryLock, timeouts, conditions)"]
    D[Running tasks?] --> E{I/O-bound?}
    E -- "yes (Java 21+)" --> V["virtual threads + Semaphore limits + structured concurrency"]
    E -- "CPU-bound" --> F["fixed pool ≈ cores, or ForkJoin / parallel streams"]
    G[Coordinating threads?] --> H["CountDownLatch / CyclicBarrier / Phaser / Semaphore / BlockingQueue"]
```


⬅️ [All modules](../README.md)

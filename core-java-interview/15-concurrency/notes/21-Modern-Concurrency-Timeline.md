# 21 — Java Concurrency, Version by Version (Java 1.0 → 28)

> Latest GA release when this was written: **JDK 27** (September 2026). Latest LTS: **JDK 25**. JDK 28 is due in March 2027.

```mermaid
timeline
    title Java concurrency evolution
    1.0 (1996) : Thread, Runnable, synchronized, wait/notify
    1.2 : ThreadLocal, Collections.synchronized* wrappers
    5 (2004) : JSR-133 memory model : java.util.concurrent (JSR-166) : Executors, Future, Locks, Atomics, ConcurrentHashMap, BlockingQueue, synchronizers
    6 : ConcurrentSkipListMap, LinkedBlockingDeque, NavigableMap
    7 : Fork/Join, Phaser, TransferQueue, ThreadLocalRandom
    8 : CompletableFuture, StampedLock, LongAdder, parallel streams, new ConcurrentHashMap
    9 : Flow (Reactive Streams), VarHandle, CF timeouts, onSpinWait
    12-14 : CF exceptionallyCompose (12), AQS rewrite (14)
    15-18 : biased locking disabled (15) and removed
    19-20 : virtual threads and structured concurrency incubate/preview; ExecutorService AutoCloseable (19); Future.state (19)
    21 LTS : Virtual threads final (JEP 444) : structured concurrency & scoped values preview
    22-23 : more previews
    24 : synchronized no longer pins (JEP 491) : Gatherers.mapConcurrent
    25 LTS : ScopedValue final (JEP 506) : structured concurrency redesign (JEP 505) : StableValue preview
    26 : structured concurrency 6th preview (JEP 525) : LazyConstant
    27 : structured concurrency 7th preview (JEP 533) : Set.ofLazy
    28 (Mar 2027) : structured concurrency FINAL (JEP 543)
```

## Java 1.0–1.4: monitors only
`Thread`, `Runnable`, `synchronized`, `wait/notify/notifyAll`, `volatile` (with weak, poorly specified semantics), `ThreadLocal` (1.2), `Collections.synchronizedXxx` (1.2), `Timer` (1.3). The original memory model was broken: double-checked locking couldn't be made correct.

## Java 5 (2004): the revolution (JSR-133 + JSR-166, Doug Lea)
* **A new Java Memory Model**: happens-before, proper `volatile` semantics (acquire/release), `final` field guarantees. DCL with volatile now works.
* **`java.util.concurrent`**: `Executor`/`ExecutorService`/`ThreadPoolExecutor`/`ScheduledThreadPoolExecutor`, `Callable`/`Future`/`FutureTask`, `Lock`/`ReentrantLock`/`ReentrantReadWriteLock`/`Condition`, `AbstractQueuedSynchronizer`, atomics, `ConcurrentHashMap` (segments), `CopyOnWriteArrayList`, all the `BlockingQueue` types, `CountDownLatch`, `CyclicBarrier`, `Semaphore`, `Exchanger`, `TimeUnit`.

## Java 6–7
* 6: `ConcurrentSkipListMap/Set`, `LinkedBlockingDeque`, `BlockingDeque`, `AbstractQueuedLongSynchronizer`.
* 7: **Fork/Join** (`ForkJoinPool`, `RecursiveTask/Action`), `Phaser`, `LinkedTransferQueue`/`TransferQueue`, `ThreadLocalRandom`, `ConcurrentLinkedDeque`.

## Java 8
* **`CompletableFuture`** / `CompletionStage`: asynchronous composition.
* **`StampedLock`** (optimistic reads), **`LongAdder` / `LongAccumulator` / `DoubleAdder`** (striped counters).
* **The new `ConcurrentHashMap`**: CAS plus per-bin locks, tree bins, cooperative resize, `compute`/`merge`, parallel bulk operations.
* `ForkJoinPool.commonPool()`, parallel streams, `CountedCompleter`.

## Java 9
* **`Flow`** (Reactive Streams interfaces) and `SubmissionPublisher`.
* **`VarHandle`**: memory access modes (plain, opaque, release/acquire, volatile) and fences, replacing `Unsafe` inside the JDK.
* CompletableFuture: `orTimeout`, `completeOnTimeout`, `delayedExecutor`, `completeAsync`, `failedFuture`, `copy`, `minimalCompletionStage`.
* `Thread.onSpinWait()`; CHM recursive-update detection.

## Java 12–18
* 12: `CompletableFuture.exceptionallyCompose`, `exceptionallyAsync`.
* 14: AQS rewritten (simpler node states, better spinning and cancellation; public behaviour unchanged).
* 15: **biased locking disabled** (JEP 374), with removal following in later releases.
* 16: `Stream.toList()`; strong encapsulation of JDK internals (`--add-exports` is now required to reach things like `jdk.internal.vm`).

## Java 19–20: Loom arrives (preview and incubator)
* Virtual threads preview (JEP 425 in 19, JEP 436 in 20).
* Structured concurrency incubator (JEP 428 in 19, JEP 437 in 20). Scoped values incubator (JEP 429 in 20).
* `ExecutorService extends AutoCloseable` (`close()`), `Future.state()`, `resultNow()`, `exceptionNow()`, `Thread.join(Duration)`, `Thread.sleep(Duration)`, `Thread.threadId()`.

## Java 21 (LTS): virtual threads final
* **JEP 444**: `Thread.ofVirtual()`, `Thread.startVirtualThread`, `Executors.newVirtualThreadPerTaskExecutor()`, `Thread.Builder`, the `isVirtual()` API.
* Structured concurrency preview (JEP 453) and scoped values preview (JEP 446).
* Sequenced collections (relevant to concurrent collections' APIs).

## Java 22–23
More previews of structured concurrency (JEP 462, 480) and scoped values (JEP 464, 481). Stream Gatherers previews (JEP 461, 473).

## Java 24
* **JEP 491: Synchronize virtual threads without pinning.** Monitors were reimplemented so a virtual thread can unmount while blocked on or inside `synchronized` / `Object.wait()`.
* **Stream Gatherers final (JEP 485)**, including `Gatherers.mapConcurrent(maxConcurrency, fn)`, which uses virtual threads.
* Structured concurrency 4th preview (JEP 499); scoped values 4th preview (JEP 487).

## Java 25 (LTS)
* **ScopedValue final (JEP 506).**
* **Structured concurrency redesigned (JEP 505, 5th preview):** the `StructuredTaskScope.open()` / `open(Joiner)` factories replace the subclasses, and `Joiner` policies were added.
* `StableValue` preview (JEP 502), which later became LazyConstant: thread-safe at-most-once initialization.
* Compact object headers become a product feature (JEP 519): smaller objects, and a different mark-word layout for locking.

## Java 26
* Structured concurrency 6th preview (JEP 525): `Joiner.onTimeout`, `allSuccessfulOrThrow()` returns a `List`, `anySuccessfulOrThrow` renamed, `join()` can be called again after an interrupt.
* Lazy constants (JEP 526): `LazyConstant`, `List.ofLazy`, `Map.ofLazy`.

## Java 27 (latest GA)
* Structured concurrency 7th preview (JEP 533): tighter exception handling, with `join()` failures surfacing as `ExecutionException` (earlier previews used `FailedException`).
* Lazy constants 3rd preview (JEP 531): `Set.ofLazy`.
* G1 becomes the default GC everywhere, and compact object headers are on by default.

## Java 28 (March 2027)
* **Structured concurrency final (JEP 543)**, with no API changes from JDK 27.
* Value objects preview (JEP 401, Valhalla): identity-free classes (you can't synchronize on them).

---

## What each era changed in how you write code
| Era | Typical code |
|---|---|
| Java 1–4 | `new Thread`, `synchronized`, `wait/notify`, hand-rolled pools |
| Java 5–7 | `ExecutorService`, `Future.get()`, `ReentrantLock`, `ConcurrentHashMap`, `BlockingQueue`, ForkJoin |
| Java 8–20 | `CompletableFuture` chains, reactive frameworks, parallel streams, LongAdder |
| Java 21+ | **blocking code on virtual threads**, `try (var exec = newVirtualThreadPerTaskExecutor())`, semaphores as limiters, ScopedValue, and structured concurrency (final in 28) |

## Where to see each feature run in this pack
| Feature | File |
|---|---|
| Monitors, wait/notify | `demos/SynchronizedDemo`, `solutions/OddEvenPrinter` |
| JMM, volatile, VarHandle | `demos/MemoryModelDemo` |
| Locks, AQS | `demos/LocksDemo`, `custom/MyAQS` |
| Executors | `demos/ExecutorsDemo`, `custom/MyThreadPoolExecutor` |
| CompletableFuture | `demos/CompletableFutureDemo`, `custom/MyFutures` |
| Atomics, LongAdder, lock-free | `demos/AtomicsDemo`, `custom/MyLockFree`, `custom/MySpinLocks` |
| Fork/Join | `demos/ForkJoinDemo`, `custom/MyForkJoinPool` |
| Virtual threads, pinning | `demos/VirtualThreadsDemo`, `custom/MyVirtualThreads` (real Continuation) |
| Structured concurrency, ScopedValue | `custom/MyStructuredConcurrency` |

**Sources:** OpenJDK JEP pages ([444](https://openjdk.org/jeps/444), [491](https://openjdk.org/jeps/491), [506](https://openjdk.org/jeps/506), [505](https://openjdk.org/jeps/505), [525](https://openjdk.org/jeps/525), [533](https://openjdk.org/jeps/533), [543](https://openjdk.org/jeps/543), [485](https://openjdk.org/jeps/485), [374](https://openjdk.org/jeps/374)); JDK 26/27 release notes.

➡️ Back to [README](../README.md)

# 100-Java-Concurrency-questions: ported and fixed

Source: `100-Java-Concurrency-questions-master` (Artem Prigoda, package `com.github.arteam`), four small Maven projects. They now live in `com.javaprep.concurrency.questions100`. The original JUnit tests became checks in `Questions100Demo`, and `PortedExamplesTest` runs both programs.

| Original | Now |
|---|---|
| `bounded-blockinq-queue/BoundedBlockingQueue` + `BoundedBlockingQueueSize` (tests) | `BoundedBlockingQueue` (fixed) + `Questions100Demo` §1–2 |
| `thread-pool-executor/PoorManThreadExecutor` + `PoorManThreadExecutorTest` | `PoorManThreadExecutor` (fixed) + `Questions100Demo` §3–4 |
| `cache-size/L1CacheSize`, `L2CacheSize`, `ExperimentalCacheSizes` (JMH) | `CacheAndFalseSharing` §1–2 |
| `false-sharing/FalseSharingBenchmark`, `Point`, `ContentedPoint` (JMH) | `CacheAndFalseSharing` §3 |

## Bugs fixed

### BoundedBlockingQueue
| Bug | Effect | Fix |
|---|---|---|
| `offer(e, timeout)` / `poll(timeout)` wait **once** (`if (enters++ > 0) return`) | Any `notifyAll` from another operation wakes the waiter, which gives up immediately, long before its timeout | Loop until a real deadline with `TimeUnit.timedWait` |
| `addAll` calls `deque.addAll` directly | A capacity-10 queue accepts 20 elements; `remainingCapacity()` goes negative | Inherit `AbstractQueue.addAll`, which uses `add` and throws when full |
| `offer(null)` relied on `ArrayDeque` to throw | Correct only by accident | Explicit `Objects.requireNonNull`, as `BlockingQueue` specifies |
| `offer(timeout)` / `poll(timeout)` were `synchronized` **and** used `synchronized (this)` inside | Redundant nesting | One monitor |
| ~15 hand-written delegating methods | Noise | Extends `AbstractQueue`; only the methods that need the monitor are written |

### PoorManThreadExecutor
| Bug | Effect | Fix |
|---|---|---|
| `shutdown()` only sets a flag | Workers already blocked in `take()` are never woken, so `awaitTermination` can hang forever (the original test passed only when the workers happened to be busy) | Queue one poison task per worker |
| `execute()` doesn't check `isShutdown` (only `submit()` does), and the check is not atomic | Tasks accepted after shutdown may never run | Check and enqueue under one lock; throw `RejectedExecutionException` |
| `catch (Exception ignore)` around `task.run()` | An `Error` (e.g. `AssertionError`, `StackOverflowError`) kills the worker, and the pool silently shrinks | Catch `Throwable` and keep the worker alive; count failures |
| `shutdownNow()` relies only on `interrupt()` | A task that catches `InterruptedException` clears the flag, and the worker blocks in `take()` again: the pool never stops | A volatile stop flag, checked after every task |
| `shutdownNow()` returns nothing | Pending tasks are lost silently | Returns the tasks that never started, like `ExecutorService` |
| `awaitTermination` polls thread states every 100 ms | Wasteful and slow to notice | `Thread.join(remaining)` |
| Unnamed threads | Unreadable thread dumps | `poor-man-<pool>-worker-<n>` |

### Cache size and false sharing
| Bug | Fix |
|---|---|
| `L2CacheSize` assumes `/sys/.../cache/index2` is L2 | Read every `index*` directory and match on `level` + `type` |
| Both throw on Windows and macOS (no `/sys`) | Report "not available" |
| `ExperimentalCacheSizes` times a **selection sort**: O(n²) compute hides any cache effect | Pointer-chasing random reads over growing arrays (Sattolo cycle), which show each cache level clearly |
| `ContentedPoint` uses `sun.misc.Contended`: removed in Java 9, and ignored for application classes unless the JVM runs with `-XX:-RestrictContended` | Manual padding (7 longs) between the two hot fields |
| JMH benchmarks, but the project has no JMH dependency | Plain timed loops, with correctness checked and timings shown |

## Results on the 2-core build machine (see `sample-output/CacheAndFalseSharing.txt`)
* Random reads: about 1.7 ns (16 KiB, L1), 4.5 ns (256 KiB, L2), 25 ns (4 MiB), 170 ns (64 MiB, main memory).
* False sharing: about 3.1 s with x and y on one cache line vs 0.44 s padded, for 2 × 50 M writes. That is roughly 7× faster.

⬅️ [Module README](../README.md)

# 19 — Interview Questions: 48 Verified Tricky Outputs + 90 Q&A (0–8 years)

> For 10+ years / architect level, see [20 — Senior Interview Questions](20-Senior-10-Plus-Years.md).

## Part A — "What's the output?" (verified by [`src/interview/TrickyOutputs.java`](../src/main/java/com/javaprep/concurrency/interview/TrickyOutputs.java), Java 21)

| # | Code | Output | Why |
|---|---|---|---|
| 1 | `new Thread(r, "worker").run()` → name inside `r` | `main` | `run()` is a plain method call; only `start()` creates a thread |
| 2 | `start()` twice | `IllegalThreadStateException` | a thread can be started once |
| 3 | `setDaemon(true)` after `start()` | `IllegalThreadStateException` | daemon status must be set before start |
| 4 | `Thread.ofVirtual().unstarted(r).setDaemon(false)` | `IllegalArgumentException` | virtual threads are always daemon |
| 5 | virtual thread `setPriority(10)` → `getPriority()` | `5` | ignored for virtual threads |
| 6 | a thread created by a daemon thread → `isDaemon()` | `true` | daemon status is inherited from the creator |
| 7 | `Thread.currentThread().join(100)` | returns after about 100 ms | joining yourself without a timeout hangs forever |
| 8 | `interrupt(); interrupted(); interrupted()` | `true, false` | `interrupted()` clears the flag |
| 9 | `interrupt()` then `sleep(1000)` → result, flag | `InterruptedException, false` | sleep throws immediately and **clears** the flag |
| 10 | `interrupt()` then `queue.take()` | `InterruptedException` | blocking queue operations are interruptible |
| 11 | `interrupt()` then `LockSupport.park()` | returns immediately, flag still `true` | park doesn't throw and doesn't clear |
| 12 | `o.wait()` outside `synchronized(o)` | `IllegalMonitorStateException` | you must own the monitor |
| 13 | `o.notify()` outside `synchronized(o)` | `IllegalMonitorStateException` | same |
| 14 | `Thread.holdsLock(o)` inside `synchronized(o)` | `true` | |
| 15 | `Integer lock = 0; lock++` → same object? | `false` | synchronizing on a reassigned boxed field locks a different object each time |
| 16 | two `"LOCK"` literals → same object? | `true` | interned strings are shared JVM-wide, so never lock on them |
| 17 | static synchronized holding; call an instance synchronized method | returns immediately | `Class` lock ≠ `this` lock |
| 18 | `lock(); lock(); unlock()` → `isLocked`, `getHoldCount` | `true, 1` | reentrant: unlock as many times as you locked |
| 19 | `unlock()` from a non-owner | `IllegalMonitorStateException` | ownership is enforced |
| 20 | `condition.await()` without the lock | `IllegalMonitorStateException` | |
| 21 | holding the read lock → `writeLock().tryLock()` | `false` | **no upgrade**: `lock()` would self-deadlock |
| 22 | holding the write lock → `readLock().tryLock()` | `true` | **downgrade** is allowed |
| 23 | `StampedLock.writeLock()` then `tryWriteLock()` | `0` | StampedLock isn't reentrant |
| 24 | `new Semaphore(1); release()` → permits | `2` | semaphores have no ownership |
| 25 | `CountDownLatch(1)`: `countDown()` twice | `0` | never goes negative |
| 26 | `CyclicBarrier(2).await()` returns: first, last | `1, 0` | arrival index counts down |
| 27 | `submit(() -> throw)` → `get()` | `ExecutionException` | exceptions are hidden in the Future until `get()` |
| 28 | `cancel(true)` on a completed future | `false` | too late |
| 29 | `invokeAny([fails, fails, "ok"])` | `ok` | the first *successful* result wins |
| 30 | `submit()` after `shutdown()` | `RejectedExecutionException` | |
| 31 | TPE(core 2, max 10, **unbounded** queue), 20 blocked tasks → poolSize | `2` | non-core threads are created only when the queue is full |
| 32 | TPE(core 0, max 5, unbounded queue): does a task run? | yes, poolSize `1` | `execute` starts a worker if the pool has zero threads |
| 33 | a periodic task throws on run 2 → runs | `2` | the exception cancels all future runs silently |
| 34 | `supplyAsync(throw IAE).handle((v, ex) -> type)` | `CompletionException` wrapping `IAE` | async failures are wrapped |
| 35 | `failed.thenApply(...)` runs? | skipped | normal-path stages are skipped on failure |
| 36 | `failed.join()` / `failed.get()` | `CompletionException` / `ExecutionException` | unchecked vs checked |
| 37 | `complete("a"), complete("b"), join()` | `true, false, a` | the first completion wins |
| 38 | `allOf(a, b).join()` | `null` | allOf is `CompletableFuture<Void>`; join the parts yourself |
| 39 | `slow.orTimeout(50ms).join()`; `isDone`; did the supplier keep running? | `CompletionException; true; true` | the timeout completes the future but **doesn't stop the work** |
| 40 | `completedFuture(1).thenApply(x -> thread)` | `main` | non-async stages on an already-complete future run in the caller |
| 41 | `ai=5: getAndIncrement(), incrementAndGet()` | `5, 7` | |
| 42 | `AtomicReference<Integer>(1000).compareAndSet(1000, 1)` | `false` | CAS compares **references**; 1000 isn't cached, so it's a new object |
| 43 | `AtomicReference<Integer>(100).compareAndSet(100, 1)` | `true` | Integer cache −128..127 |
| 44 | ThreadLocal set in main → read in another thread | `null` | per-thread values |
| 45 | InheritableThreadLocal set in main → read in a child | `parent` | copied when the child is created |
| 46 | `ConcurrentHashMap.put("k", null)` | `NullPointerException` | no nulls in CHM |
| 47 | CHM: put while iterating `keySet()` | no exception | weakly consistent iterators |
| 48 | `unpark(self)` then `park()` | returns at once | the permit is remembered |

---

## Part B — 90 Questions with Answers

### B1. Basics (1–15)
1. **Process vs thread?** A process has its own address space; threads share their process's heap but each has its own stack and program counter.
2. **Ways to create a thread?** Extend `Thread`; `Runnable` + `Thread`; `Callable` + executor; `Thread.ofPlatform()`/`ofVirtual()` (21); virtual-thread executor; `CompletableFuture`.
3. **Runnable vs Callable?** Callable returns a value and may throw checked exceptions.
4. **`start()` vs `run()`?** `start()` creates a thread that calls `run()`; calling `run()` directly runs it on the current thread.
5. **Thread states?** NEW, RUNNABLE, BLOCKED (waiting for a monitor), WAITING, TIMED_WAITING, TERMINATED.
6. **BLOCKED vs WAITING?** BLOCKED = waiting to enter `synchronized`. WAITING = `wait`/`join`/`park`, which includes `ReentrantLock.lock()`.
7. **What is a daemon thread?** A background thread that doesn't keep the JVM alive. Its `finally` blocks may not run at exit.
8. **`sleep` vs `wait`?** sleep keeps locks and doesn't need one; wait must hold the monitor, releases it, and is woken by notify.
9. **`yield()`?** A scheduler hint to let others run; often a no-op.
10. **What does `join()` do?** It waits for a thread to finish, and establishes happens-before with everything that thread did.
11. **Can you restart a terminated thread?** No; create a new one.
12. **Thread priority?** A 1–10 hint that the OS may ignore; ignored for virtual threads.
13. **What happens to an uncaught exception in a thread?** The thread dies and the uncaught-exception handler is invoked (or the stack trace is printed). Other threads are unaffected.
14. **Why are `stop()`/`suspend()` gone?** stop releases locks mid-update (corrupted objects), and suspend holds locks forever (deadlock). Both now throw UOE.
15. **How do you stop a thread properly?** Cooperatively: `interrupt()` plus checking the flag or handling `InterruptedException`, or a volatile flag.

### B2. Synchronization & JMM (16–32)
16. **What does `synchronized` guarantee?** Mutual exclusion, visibility (unlock happens-before the next lock), and reentrancy.
17. **What is reentrancy?** The same thread can re-acquire a lock it already holds; a hold count is kept.
18. **Static vs instance synchronized?** They lock `Class` and `this` respectively, which are independent locks.
19. **Why lock on a private final object?** Outside code can't lock it, which prevents interference and deadlocks.
20. **What is a race condition?** A result that depends on timing: read-modify-write or check-then-act on shared state.
21. **What is a data race?** Unsynchronized concurrent access to a variable where at least one access is a write and there's no happens-before ordering.
22. **What does `volatile` do?** It gives visibility and ordering (acquire/release, sequential consistency for volatile accesses) and atomic 64-bit reads and writes. It does **not** make `++` atomic.
23. **When is volatile enough?** A single writer, or writes that don't depend on the current value: flags, publication of immutable objects.
24. **What is happens-before?** A guarantee that one action's effects are visible to another. Rules: program order, monitor, volatile, start, join, interrupt, transitivity, plus everything in j.u.c.
25. **Why does a non-volatile stop flag sometimes never stop the loop?** The JIT hoists the read out of the loop (see MemoryModelDemo).
26. **Double-checked locking: why does it need volatile?** Without it, the reference can be published before the constructor's writes are visible.
27. **Best lazy singleton?** The holder idiom or an enum.
28. **What do `final` fields guarantee?** Correctly constructed objects show their final fields to all threads without synchronization (provided `this` doesn't escape).
29. **What is safe publication?** Making a reference available via a static initializer, volatile/atomic, a final field, a lock, or a concurrent collection.
30. **Word tearing?** Non-volatile `long`/`double` writes may be split on 32-bit JVMs.
31. **Why always call `wait()` in a loop?** Spurious wake-ups, stolen conditions, and notifyAll waking threads that can't proceed.
32. **`notify` vs `notifyAll`?** notify wakes one arbitrary waiter (risky with mixed conditions); notifyAll wakes all.

### B3. Locks & Atomics (33–48)
33. **`ReentrantLock` vs `synchronized`?** The lock adds tryLock, timeouts, interruptible waits, fairness, multiple conditions and monitoring, but you must unlock in `finally`.
34. **What is fairness? What does it cost?** FIFO acquisition; much lower throughput (see the LocksDemo numbers).
35. **What is `Condition`?** A separate wait set bound to a lock (`await`/`signal`).
36. **ReadWriteLock rules?** Many readers or one writer; downgrade is allowed, upgrade deadlocks.
37. **StampedLock optimistic read?** Read without locking, then `validate(stamp)`; fall back to a read lock if a write happened. Not reentrant, no conditions.
38. **What is `LockSupport`?** park/unpark with a single permit; the primitive under AQS.
39. **What is AQS?** A framework with an int state, a FIFO queue of parked threads, and template tryAcquire/tryRelease methods. ReentrantLock, Semaphore, CountDownLatch and RRWL are built on it.
40. **What is CAS?** An atomic compare-and-swap instruction; the basis of lock-free algorithms.
41. **The ABA problem?** A value changes A→B→A and a CAS wrongly succeeds; fix with `AtomicStampedReference`.
42. **`AtomicInteger.incrementAndGet` vs `getAndIncrement`?** Returns the new value vs the old one.
43. **`updateAndGet` caveat?** The function may run several times under contention, so it must be pure.
44. **`LongAdder` vs `AtomicLong`?** LongAdder stripes counts across cells (fast under contention); `sum()` isn't an atomic snapshot.
45. **What is false sharing?** Unrelated variables on one cache line causing invalidation traffic; fix with padding or `@Contended`.
46. **Field updaters / VarHandle?** Atomic operations on volatile fields without a wrapper object per instance.
47. **Lock-free vs wait-free?** Some thread always progresses vs every thread finishes in bounded steps.
48. **Spin lock: when?** For very short critical sections with threads ≤ cores; otherwise park.

### B4. Executors & Futures (49–66)
49. **Why use thread pools?** To reuse threads, bound concurrency, and queue work.
50. **The `ThreadPoolExecutor` parameters?** core, max, keepAlive, queue, threadFactory, rejection handler.
51. **The task-submission order?** Core threads first, then the queue, then threads up to max, then rejection.
52. **Why doesn't the pool grow beyond core?** The queue is unbounded, so it never reports full.
53. **The rejection policies?** Abort (default), CallerRuns (back-pressure), Discard, DiscardOldest.
54. **The `newFixedThreadPool` / `newCachedThreadPool` risks?** An unbounded queue (OOM) / unbounded threads.
55. **`shutdown` vs `shutdownNow`?** Graceful (finishes queued tasks) vs interrupting running tasks and returning the queue.
56. **`execute` vs `submit`?** execute throws in the worker (handler); submit captures the exception in the Future.
57. **How to size a pool?** CPU-bound ≈ cores; I/O-bound ≈ cores × (1 + wait/compute); then measure.
58. **`invokeAll` vs `invokeAny`?** All results vs the first successful one (the others are cancelled).
59. **`scheduleAtFixedRate` vs `scheduleWithFixedDelay`?** The period is measured start-to-start vs end-to-start; runs never overlap.
60. **What happens if a scheduled task throws?** Future runs are cancelled.
61. **Future's limitations?** Blocking only, no callbacks, no composition, no manual completion.
62. **`thenApply` vs `thenCompose`?** map vs flatMap (for functions that return a CF).
63. **`thenCombine` vs `allOf`?** Two futures and a combiner vs N futures returning Void.
64. **`exceptionally` vs `handle` vs `whenComplete`?** Recover on failure / map both outcomes / observe without changing the result.
65. **Which thread runs `thenApply`?** The completing thread, or the caller if already complete. `*Async` uses commonPool or your executor.
66. **Does `orTimeout` cancel the task?** No; it only completes the future exceptionally.

### B5. Synchronizers, collections, ForkJoin (67–80)
67. **CountDownLatch vs CyclicBarrier?** One-shot, waiting for events vs reusable, parties waiting for each other.
68. **Semaphore use cases?** Limiting concurrency (connection or API limits), bounded buffers.
69. **Phaser?** A reusable barrier with dynamic registration and phases.
70. **Exchanger?** Two threads swap objects at a rendezvous point.
71. **The BlockingQueue method families?** add/remove/element (throw), offer/poll/peek (special value), put/take (block), timed offer/poll.
72. **ArrayBlockingQueue vs LinkedBlockingQueue?** A bounded array with one lock vs optionally bounded nodes with two locks.
73. **SynchronousQueue?** A zero-capacity hand-off.
74. **Why does ConcurrentHashMap forbid null?** Ambiguity between "absent" and "null" under concurrency.
75. **CopyOnWriteArrayList?** A copy per write and snapshot iterators; for read-mostly data.
76. **Fail-fast vs weakly consistent iterators?** CME vs never throwing and possibly missing concurrent changes.
77. **How does work stealing work?** Own deque LIFO, steal FIFO from others; joins help instead of blocking.
78. **The common pool parallelism?** Cores − 1. It's shared by parallel streams and CF async.
79. **Parallel stream pitfalls?** Shared mutable state, poor splitting (LinkedList), blocking in the common pool, small N.
80. **RecursiveTask idiom?** Fork one half, compute the other, then join.

### B6. Modern Java (81–90)
81. **What are virtual threads?** Lightweight JDK-scheduled threads (Java 21) that unmount on blocking I/O; you can have millions.
82. **When do virtual threads help?** I/O-bound, high-concurrency workloads. Not CPU-bound work.
83. **What is pinning?** A virtual thread that can't unmount (synchronized in JDK 21–23, native frames), so it blocks its carrier.
84. **Should you pool virtual threads?** No. Create one per task and limit resources with a Semaphore.
85. **ThreadLocal with virtual threads?** It works, but expensive per-thread caches multiply; prefer ScopedValue.
86. **What is a ScopedValue?** An immutable value bound for a call's dynamic extent, inherited by structured subtasks (final in JDK 25).
87. **What is structured concurrency?** Subtasks scoped to a block: failure cancels siblings and no thread outlives the scope (preview in JDK 21–27, final in 28).
88. **StructuredTaskScope vs CompletableFuture?** Automatic cancellation and parent-child lifetimes, plus blocking-style code, vs manual composition.
89. **`ExecutorService` as AutoCloseable?** Java 19+: `close()` = shutdown + await, ideal with try-with-resources.
90. **New Future methods in 19?** `state()`, `resultNow()`, `exceptionNow()`.

---

## Part C — Coding problems (solutions in [`src/solutions/`](../src/main/java/com/javaprep/concurrency/solutions/))
| Problem | Key tool |
|---|---|
| Print in order (LC 1114) | CountDownLatch chain |
| Odd/even printer, 3 ways | wait/notify, Semaphores, Lock + Conditions |
| K threads round-robin | one Condition per thread |
| FooBar, ZeroEvenOdd, H2O (LC 1115–1117) | Semaphores + CyclicBarrier |
| FizzBuzz multithreaded (LC 1195) | Lock + Condition + signalAll |
| Dining philosophers (LC 1226) | ordering / butler semaphore / tryLock |
| Producer-consumer, 4 ways | monitor, conditions, semaphores, BlockingQueue |
| Readers-writers | semaphores (starvation) vs RRWL |
| Bank transfer | global lock ordering + consistent snapshot |
| Parallel merge sort | ForkJoin RecursiveAction |
| Concurrent web crawler | virtual threads + newKeySet + Phaser + Semaphore |
| Token-bucket rate limiter | lock-free CAS on an immutable state |
| Thread-safe singleton, 6 ways | DCL + volatile, holder, enum |
| Memoizer | CHM + FutureTask (compute once) |
| Parallel matrix multiply | parallel streams / blocked tasks |

➡️ Next: [20 — Senior / 10+ Years](20-Senior-10-Plus-Years.md)

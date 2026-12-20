# 20 — Senior / Lead / Architect Concurrency Interview Questions (10+ Years)

At this level the questions are about **mechanisms, trade-offs, failure modes in production, and design**. Each answer below gives the mechanism, then the trade-off, then what you'd actually do.

**Sections:** [A. Internals](#a-internals-115) · [B. JMM & correctness](#b-memory-model--correctness-1626) · [C. Performance & scalability](#c-performance--scalability-2736) · [D. Design scenarios](#d-design-scenarios-3746) · [E. Production incidents](#e-production-incidents-4756) · [F. Modern Java (21–28)](#f-modern-java-2128-5766) · [G. Rapid fire](#g-rapid-fire)

---

## A. Internals (1–15)

**1. Walk through `ReentrantLock.lock()` under contention, down to the OS.**
The non-fair fast path is a CAS on AQS `state` from 0 to 1. On failure: re-check for reentrancy (the owner increments state), then create a Node, CAS it onto the tail (prev set first), and loop. If the predecessor is the head, try to acquire again; otherwise spin briefly (JDK 14+) and then `LockSupport.park`, which on Linux uses a per-thread mutex and condition variable (`pthread_cond_wait`) and finally a futex syscall. `unlock()` sets the state with a volatile write and unparks the head's successor. Barging is allowed, which keeps throughput high.

**2. Why does AQS scan backwards from the tail?**
Enqueue sets `node.prev` and then CASes `tail`; `pred.next` is written **after** that CAS. So `next` can be briefly null or stale while `prev` is always consistent for every node reachable from `tail`. The releaser therefore treats `next` as a hint and falls back to a backward scan.

**3. How does `synchronized` work in HotSpot today?**
Uncontended: lightweight locking (a CAS on the mark word; newer JDKs record ownership in a per-thread lock stack). Contention, `wait()`, or a need for the identity hash **inflates** the lock to an `ObjectMonitor` (owner, recursions, entry list, wait set), which spins adaptively and then parks. Biased locking was disabled in JDK 15 (JEP 374) and later removed: its revocation needed safepoints and cost more than it saved on modern workloads. Idle monitors are deflated asynchronously.

**4. Explain the `ThreadPoolExecutor` `ctl` field and why it's a single int.**
The high 3 bits hold the run state (RUNNING, SHUTDOWN, STOP, TIDYING, TERMINATED) and the low 29 bits the worker count. Packing both into one `AtomicInteger` lets `addWorker` check the state **and** reserve a worker slot in a single CAS, with no lock and no window where a shutdown could slip in between the check and the increment.

**5. Why does `ThreadPoolExecutor.Worker` extend AQS instead of using ReentrantLock?**
It needs a **non-reentrant** lock. `shutdown()` interrupts only idle workers by trying to lock each one; a busy worker holds its own lock, so `tryLock` fails and it isn't interrupted mid-task. If the lock were reentrant, a task that called `setCorePoolSize` (which interrupts idle workers) could interrupt its own thread. The state starts at −1 to suppress interrupts until the worker actually starts.

**6. How does `CompletableFuture` avoid deep recursion and lost callbacks?**
Dependents sit on a Treiber stack. `complete()` CASes the result once, then `postComplete` pops dependents in a loop. When a fired dependent completes another future, its dependents are pushed onto the current stack instead of recursing (which avoids stack overflow on long chains). A registering thread re-checks `result` after a successful push and runs `postComplete` itself if it raced with completion.

**7. How does `ConcurrentHashMap` achieve lock-free reads and cooperative resizing?**
Reads use volatile/acquire loads of the table, nodes and values. Writes CAS empty bins, or lock the bin's head node. Resizing splits the table into strides that any thread can claim via `transferIndex`; moved bins become `ForwardingNode`s, and readers follow them into the new table. Tree bins use a `TreeBin` with a read/write `lockState`, so readers never block. The counter uses `CounterCell`s, like `LongAdder`. (See the collections pack for implementations.)

**8. What exactly does `LockSupport.park` guarantee?**
It returns when the permit is available (consuming it), when the thread is interrupted (flag left set, no exception), after a timeout, or **spuriously**. There's one permit, and it doesn't accumulate. So callers must always re-check their condition in a loop. The upside is that an `unpark` issued before `park` isn't lost, which is why it beats `wait/notify` as a building block.

**9. How does fork/join avoid starvation deadlock when every worker is joining?**
`join()` doesn't simply block. It first tries to pop the task from its own deque and run it ("tryUnpush"). If the task was stolen, it **helps**: it runs other tasks from its deque, or finds the thief and steals back from it. As a last resort it may activate a compensating thread (`tryCompensate`). `MyForkJoinPool.java` shows the helping logic, and also shows that the same recursion on a fixed pool with blocking `get()` deadlocks.

**10. What's the difference between `Semaphore(1)` and a lock?**
A semaphore has no owner: any thread can release it, its count can exceed the initial value, and it isn't reentrant (re-acquiring self-deadlocks). A lock has an owner, is reentrant, supports Conditions and is visible to deadlock detection. Use a binary semaphore when the releaser is legitimately a different thread (signalling); otherwise use a lock.

**11. Why can `ReentrantReadWriteLock` starve writers, and how does the JDK mitigate it?**
With pure reader preference, readers that keep arriving keep the read count above 0 forever (the semaphore readers-writers solution in `src/solutions/ReadersWriters.java` shows the writer starving). RRWL's non-fair mode makes a new reader **block if the queue head is a writer** (`readerShouldBlock` → `apparentlyFirstQueuedIsExclusive`). Fair mode is strict FIFO.

**12. How does `StampedLock` implement optimistic reads?**
It's a sequence lock. The state has a version counter whose low bits encode write/read modes. `tryOptimisticRead` returns the current stamp if it's not write-locked. `validate` issues a load fence and compares stamps: any intervening write changed the version. The optimistic section must tolerate inconsistent reads, so it copies fields to locals and doesn't dereference unvalidated pointers.

**13. What does `Thread.onSpinWait()` do, and when should you use it?**
It's an intrinsic for the x86 `PAUSE` instruction (and an equivalent on ARM). It reduces power use and pipeline flushes in spin loops, and helps a hyper-threaded sibling. Use it only in short spin-then-park loops, never as a substitute for blocking.

**14. How do virtual threads unmount at the bytecode level?**
Blocking operations in the JDK (sockets via an internal poller, `LockSupport.park`, `Thread.sleep`, …) detect a virtual thread and call `Continuation.yield`. The frames between the continuation entry and the yield point are copied into a heap `StackChunk`; the carrier returns to the scheduler. On resume, frames are thawed lazily, so only the top frames are copied back. Native frames or (before JDK 24) held monitors make the yield fail; that's **pinning**. `src/custom/MyVirtualThreads.java` does this with the real `Continuation` class.

**15. What makes `ThreadLocal` leak, mechanically?**
`ThreadLocalMap` lives in the Thread. Entries have **weak keys** (the ThreadLocal) and **strong values**. When a ThreadLocal is unreachable, its key is cleared but the value stays strongly reachable from the long-lived thread, until a later `get`/`set`/`remove` happens to probe that slot (`expungeStaleEntry` / `cleanSomeSlots`). In pools that can be never. If the value references its class loader, a whole web application leaks on redeploy.

---

## B. Memory model & correctness (16–26)

**16. What is DRF-SC, and why should application developers care?**
**D**ata-**R**ace-**F**ree programs behave **S**equentially **C**onsistently. If every conflicting access is ordered by happens-before (locks, volatiles, j.u.c. hand-offs), you never have to reason about reordering. The practical rule: eliminate data races rather than reasoning about which reorderings are "probably fine".

**17. Is this correct? `if (!initialized) { init(); initialized = true; }` with `volatile boolean initialized`**
No. It's check-then-act: two threads can both see false and both run `init()`. Volatile gives visibility, not atomicity. Fix with `AtomicBoolean.compareAndSet(false, true)` if init may run concurrently with readers but must happen once, or a lock or holder idiom if readers must wait for init to finish.

**18. A read-mostly configuration object is replaced every minute. How do you share it?**
Use an immutable object (`record` + `Map.copyOf`) published through a `volatile` field or an `AtomicReference`. Readers do one volatile read and never block; the writer builds a new object and swaps it in. If updates depend on the old value, use `updateAndGet` with a pure function. That's copy-on-write without a lock.

**19. Explain release/acquire vs volatile (sequentially consistent) semantics, and when you'd use the weaker form.**
Release/acquire (`setRelease`/`getAcquire`) orders accesses around a single hand-off variable, which is enough for producer→consumer publication. Volatile additionally gives a single total order over all volatile accesses (it forbids store-to-load reordering; on x86 that costs a `lock`-prefixed instruction or `mfence` on stores). Use release/acquire in hot single-writer hand-offs (queues, ring buffers); on ARM and POWER the saving is real. Stick with volatile unless you've measured a need.

**20. What can go wrong when `this` escapes during construction?**
Another thread can see the object before its constructor finishes. That includes final fields, whose freeze guarantee depends on `this` not escaping. Typical causes: starting a thread, registering a listener, or publishing to a static field inside the constructor. Fix with a static factory that constructs fully first and then registers or starts.

**21. How do you test concurrent code properly?**
1. Use **jcstress** for memory-model-level properties (it runs actors in tight interleavings across many iterations).
2. Write stress tests with start latches, many iterations, invariant checks and randomized operations.
3. Compare against a reference implementation (as the `src/custom` tests do).
4. Add `Thread.yield()` or sleeps in test builds to widen race windows.
5. Use static analysis (Error Prone, SpotBugs, `@GuardedBy`).
6. Run the thread-dump and deadlock checks in CI.

Accept that tests can't prove absence: also **reason** about happens-before edges.

**22. Why is `Collections.synchronizedList(list).forEach(...)` safe but `for (x : syncList)` isn't?**
The wrapper's `forEach`, `removeIf` and `replaceAll` are overridden to run inside `synchronized(mutex)`. The enhanced for-loop uses `iterator()`, which isn't synchronized, so you must wrap it in `synchronized(list) {}` yourself.

**23. Where is happens-before established in `ExecutorService` and `CompletableFuture`?**
Actions before `submit()` happen-before the task runs. The task's actions happen-before `Future.get()` returns. `complete(v)` happens-before dependent actions and `join()`. `BlockingQueue.put` happens-before the `take` that receives the element. `CountDownLatch.countDown` happens-before a successful `await`. This is why data passed through these APIs needs no extra volatile.

**24. Can the JIT eliminate locks? Can it merge them?**
Yes. **Lock elision** removes locks on objects proven thread-local by escape analysis (for example a local `StringBuffer`). **Lock coarsening** merges adjacent synchronized blocks on the same lock. Both are legal under the JMM because they don't add observable behaviours for correctly synchronized code. They're also why naive micro-benchmarks of locking can be misleading: use JMH with care.

**25. Interrupts in library code: what's your policy?**
Library code that blocks should either **propagate** `InterruptedException` (declare it) or, if it can't (for example inside `Runnable.run`), **restore** the flag with `Thread.currentThread().interrupt()` and return promptly. Never swallow it: the thread's owner (a pool, a structured scope) uses interrupts for cancellation.

**26. What's the difference between cancellation in `Future.cancel(true)`, `CompletableFuture.cancel(true)` and `StructuredTaskScope`?**
`FutureTask.cancel(true)` interrupts the running thread. `CompletableFuture.cancel` only completes the future with `CancellationException`: it has no idea which thread computes it, so nothing is interrupted and the work continues. `StructuredTaskScope` cancellation interrupts all unfinished subtask threads and waits for them in `close()`.

---

## C. Performance & scalability (27–36)

**27. Your service has 200 platform threads and high p99 latency under load; CPU is at 30%. What do you look at?**
Low CPU with high latency means threads are **waiting**. Take thread dumps: are threads BLOCKED on one monitor (lock contention), WAITING on pool connections (an exhausted JDBC or HTTP pool), or in socket reads (slow downstream)? Use JFR `jdk.JavaMonitorEnter` and `jdk.ThreadPark` for contention, plus pool metrics. Fixes: right-size the downstream pools, add timeouts and bulkheads, remove locks from hot paths, or move I/O-bound handling to virtual threads, with semaphores protecting the downstream services.

**28. When does adding threads make things slower?**
When work is CPU-bound and threads exceed cores (context switches, cache thrashing), when contention on a shared lock or cache line grows (Amdahl's serial fraction plus coherence traffic: the **Universal Scalability Law** adds a contention term and a crosstalk term, so throughput can **drop** after a peak), or when memory bandwidth is saturated.

**29. How would you reduce contention on a hot counter, map or lock?**
In rough order: avoid sharing (per-thread or per-request aggregation, merged later); **stripe** (LongAdder, ConcurrentHashMap, lock striping by key hash); use immutable snapshots with copy-on-write; shorten critical sections (no I/O inside locks); use read-write or optimistic locking for read-heavy access; or go lock-free (CAS) where the operation is small.

**30. Explain false sharing with a concrete example and its fix.**
A `long[] counters` with one slot per thread: slots 0–7 share a 64-byte line, so each increment invalidates the other cores' copies and throughput collapses. Fixes: pad each counter to its own line (`@Contended`, manual padding, or index × 16), or use `LongAdder` (padded cells). Detect it with perf c2c / VTune "HITM" events, or by benchmarking padded vs unpadded versions.

**31. Platform-thread pool sizing for a mixed workload?**
Separate pools per workload class (bulkheads): a CPU pool of about N cores, I/O pools sized by Little's law (concurrency ≈ throughput × latency) or the wait/compute ratio, all with **bounded queues** and explicit rejection. Measure queue wait time as a first-class SLI. On Java 21+, consider virtual threads for the I/O part, guarded by semaphores sized to downstream capacity.

**32. Why might `parallelStream()` hurt a web service?**
It runs on the **shared common pool** (cores − 1 threads). Concurrent requests that all use parallel streams compete for the same few threads, one blocking task starves everyone, and splitting overhead dominates for small collections. Use parallel streams for large, CPU-heavy, stateless batch work, or run them inside a dedicated pool.

**33. `LinkedBlockingQueue` vs `ArrayBlockingQueue` vs Disruptor for a 1M msg/s pipeline?**
LBQ has two locks (producers don't contend with consumers) but allocates a node per message, which means GC pressure. ABQ has one lock and no allocation but contends between producers and consumers. At millions of messages per second, both lose to a **ring buffer** with sequence counters, padding, batching and busy-spin or yield wait strategies (LMAX Disruptor, JCTools SPSC/MPSC queues). The choice also depends on the producer/consumer cardinality (SPSC is far cheaper than MPMC).

**34. How do you measure lock contention in production safely?**
JFR is low-overhead and always-on capable: watch `jdk.JavaMonitorEnter` (threshold e.g. 10 ms), `jdk.ThreadPark`, and `jdk.VirtualThreadPinned`. Also async-profiler in `-e lock` mode, `ThreadMXBean.setThreadContentionMonitoringEnabled` (some overhead), and APM traces showing time spent waiting. Correlate with latency percentiles.

**35. What's the cost of a context switch, and how do virtual threads change the calculus?**
A platform-thread switch costs microseconds (a kernel transition plus scheduler work and cache and TLB pollution). A virtual-thread switch is a user-space continuation yield and resume: it copies a few frames, costs hundreds of nanoseconds, and involves no kernel. That's why thread-per-request with blocking I/O becomes viable at high concurrency. CPU-bound throughput doesn't change.

**36. How do you avoid convoys and thundering herds?**
Use `signal()` with separate Conditions instead of `notifyAll()`, hold locks briefly, avoid one hot lock (stripe it), use jittered back-off for retries, and use single-flight or memoizer patterns so a cache miss triggers one load rather than N.

---

## D. Design scenarios (37–46)

**37. Design a thread-safe in-memory cache with per-key "compute once" and TTL.**
Use `ConcurrentHashMap<K, CompletableFuture<V>>` with `computeIfAbsent(k, k -> CompletableFuture.supplyAsync(load, ioExecutor))`. Concurrent callers share one future, the load runs outside the bin lock, and failed futures are removed. For TTL, store `(future, expiresAt)` and refresh lazily, or with a scheduled sweeper. For a bounded size, use Caffeine (W-TinyLFU) rather than building eviction yourself. See [`src/solutions/Memoizer.java`](../src/main/java/com/javaprep/concurrency/solutions/Memoizer.java).

**38. Design a rate limiter shared by 32 threads with 10k checks per second.**
A lock-free token bucket holds an immutable state `(tokens, lastRefill)` in an `AtomicReference`; refill is computed from elapsed time; the CAS is retried on contention ([`TokenBucketRateLimiter.java`](../src/main/java/com/javaprep/concurrency/solutions/TokenBucketRateLimiter.java)). For per-key limits, use `ConcurrentHashMap.computeIfAbsent` and evict idle keys. For a distributed limit, use Redis (a Lua script) or a sliding-window log. Discuss burst capacity and whether rejected calls queue or fail fast.

**39. Design a job scheduler that runs millions of delayed tasks with cancellation.**
`ScheduledThreadPoolExecutor` (a heap: O(log n) insert, cancelled tasks linger unless `setRemoveOnCancelPolicy(true)`) works for thousands. For millions with coarse precision, use a **hierarchical timing wheel** (Netty `HashedWheelTimer`, Kafka's purgatory): O(1) insert and cancel, with ticks of about 1–10 ms. For durability, add persistence and lease-based distributed workers (Quartz, db-scheduler). Execution handoff goes to a bounded worker pool.

**40. Design request fan-out: call 5 services, return within 300 ms with partial results.**
On Java 21+, use virtual threads with a structured scope (or `invokeAll` with a timeout). Each call gets its own timeout and a fallback value; there's an overall deadline; and when the deadline hits, the remaining calls are cancelled (interrupted). With CompletableFuture: `supplyAsync(call, vexec).completeOnTimeout(fallback, …)` per call, then `allOf`. Note that CF timeouts don't cancel the underlying work, so the HTTP client also needs request timeouts. Add bulkheads (semaphores) per downstream service.

**41. Design an order-matching engine core that must process 1M orders/s with deterministic results.**
Use a single-threaded matching loop per instrument shard (no locks in the hot path: the single-writer principle), fed by a lock-free MPSC ring buffer, with journaling and replication off the critical path through separate consumers (the LMAX architecture). Data structures: `TreeMap<price, ArrayDeque<Order>>`, or arrays indexed by tick, plus primitive maps keyed by order id. Concurrency comes from sharding by instrument, not from locking shared books.

**42. Design graceful shutdown for a service with in-flight requests, consumers and scheduled jobs.**
Order matters: (1) stop accepting new traffic (deregister from the load balancer, close listeners); (2) stop consumers from fetching new messages; (3) `shutdown()` the executors so in-flight work completes, with `awaitTermination(timeout)`; (4) `shutdownNow()` for stragglers (they must honour interrupts); (5) flush and commit offsets and close resources. Use a shutdown hook or framework lifecycle, idempotent handlers, and make sure tasks restore or propagate interrupts.

**43. A legacy codebase uses `synchronized` everywhere and is moving to virtual threads on JDK 21. What's your plan?**
Find synchronized blocks that **block on I/O** (JFR `VirtualThreadPinned`, `-Djdk.tracePinnedThreads=full`, a code search for synchronized around JDBC or HTTP). Replace those with `ReentrantLock`, or restructure so I/O happens outside the lock. Pure-CPU synchronized blocks are fine. Bound downstream concurrency with semaphores, because the thread pool used to do that implicitly. Remove ThreadLocal caches that assumed pooled threads. Or upgrade to JDK 24+, where JEP 491 removes most monitor pinning.

**44. Design a producer-consumer pipeline where consumers are sometimes slower than producers.**
Use a **bounded** queue, plus a decision about what happens when it's full: block producers (back-pressure), apply `CallerRunsPolicy`, drop (with metrics) or spill to disk. Batch with `drainTo` to amortise per-message cost. Scale consumers, but cap them by downstream capacity. Monitor queue depth and age. In reactive systems, use demand-based back-pressure (Reactive Streams / `Flow`).

**45. How would you build a "single-flight" mechanism: if 100 requests miss the cache for the same key at once, only one hits the DB?**
Use `ConcurrentHashMap.computeIfAbsent(key, k -> loadFuture())` storing a future (not the value); the others wait on the same future; remove it on completion or failure. Or use Caffeine's `AsyncLoadingCache`. Don't do the DB call inside `computeIfAbsent`'s function synchronously: the bin lock would block unrelated keys in that bin.

**46. Design a work queue where each customer's events must be processed in order, but different customers in parallel.**
**Partition by key:** hash the customer id to one of N single-threaded executors (or N queues each with one consumer). Order is preserved per key and there's parallelism across keys. Handle hot keys (one customer dominating) with monitoring, or by splitting work within the key if ordering allows. That's the Kafka partition model in-process. With virtual threads, use a per-key mailbox (an actor) created on demand.

---

## E. Production incidents (47–56)

**47. All request threads are stuck; the thread dump shows them WAITING in `HikariPool.getConnection`. Root causes?**
Connection-pool exhaustion: connections leaked (not closed in `finally` / try-with-resources), long transactions, slow queries, a pool size below the effective concurrency, or **nested acquisition** (a thread holding one connection requests a second while every connection is held by threads doing the same: a pool deadlock). Fix the leak (leak detection threshold), set timeouts, size the pool against DB capacity, and avoid nested acquisition.

**48. CPU at 100% and throughput collapsed after a release. The thread dump shows many RUNNABLE threads in one `HashMap.get`, or in a CAS retry loop.**
For a HashMap: unsynchronized concurrent modification (an infinite loop in Java 7 resizes, corrupted bins in later versions); fix with ConcurrentHashMap. For a CAS loop: extreme contention on one atomic, so stripe it (LongAdder) or shard it. Also check for busy-wait loops without back-off introduced by the release.

**49. Intermittent deadlock that appears only under load. How do you find and fix it?**
Capture thread dumps when it happens (`jcmd Thread.print`, which reports "Found one Java-level deadlock"), or run a watchdog that calls `ThreadMXBean.findDeadlockedThreads()` and logs the stacks. Identify the lock-order inversion, and fix it with a global ordering, `tryLock` with a timeout, coarser locking, or by removing callbacks made while holding locks (alien method calls). Add a regression stress test.

**50. Memory grows over days; the heap dump shows millions of `ThreadLocalMap$Entry` values, or huge `LinkedBlockingQueue` nodes.**
ThreadLocal: values set in pooled threads without `remove()`, so add try/finally cleanup or filters. Queue: an unbounded executor queue accumulating tasks faster than they're processed, so bound it, add back-pressure, and alert on depth.

**51. Tasks submitted to an executor "disappear": no result, no error.**
They were `submit`ted and the Futures were never checked, so exceptions are stored silently. Or a periodic scheduled task threw once, which cancelled future runs. Or tasks were rejected with `DiscardPolicy`. Fix: use `execute` with an uncaught handler, or log in `afterExecute`, wrap task bodies in try/catch with logging, monitor rejections, and use structured concurrency, where failures propagate.

**52. After moving to virtual threads, throughput got *worse* and the DB is overloaded.**
The old platform pool (say 200 threads) implicitly capped DB concurrency. With virtual threads, thousands of requests hit the DB at once. Add a `Semaphore` or a properly sized connection pool with a short acquisition timeout, and maybe a queue. Also check for pinning (synchronized around JDBC on JDK 21–23), which serialises carriers.

**53. A `CompletableFuture` chain occasionally never completes.**
Causes: a stage that is never completed (a manual `new CompletableFuture<>()` path that misses `complete` on an exception branch); a dependency on a future in a thread pool that's deadlocked or starved (blocking `join()` inside common-pool tasks); or an exception swallowed in `whenComplete` side effects. Fix: always complete in `finally` or `handle`, add `orTimeout` on every external call, don't block in pool threads, and add debug logging of state with `getNumberOfDependents()` / `state()`.

**54. Your service uses `parallelStream` and `CompletableFuture.supplyAsync()` without an executor; under load everything stalls.**
Both share `ForkJoinPool.commonPool()` (cores − 1 threads). Blocking I/O in `supplyAsync` tasks starves parallel streams and every other async stage. Fix: a dedicated executor for blocking work (virtual threads on Java 21+), parallel streams only for CPU work, and alerts on common-pool saturation.

**55. Timeouts don't seem to work: requests hang far beyond `future.get(2, SECONDS)`.**
`get` times out, but the **task keeps running**, holding resources (connections, threads). Without cancellation and an interrupt-aware task (or I/O timeouts in the client), resources pile up. Fix: set I/O-level timeouts (socket and read), `cancel(true)` on timeout, and make tasks responsive to interrupts. For CompletableFuture, cancellation doesn't interrupt at all, so rely on client timeouts.

**56. Logging shows duplicate processing of the same message after a deploy.**
A race in idempotency checks (check-then-act on a DB row or cache), an at-least-once consumer re-delivering after a rebalance during shutdown, or two instances running a "singleton" scheduled job. Fix: atomic operations (a DB unique constraint, `INSERT ... ON CONFLICT`, a CAS in Redis), idempotent handlers with dedup keys, graceful shutdown with offset commit, and a distributed lock or leader election for singleton jobs.

---

## F. Modern Java (21–28) (57–66)

**57. Virtual threads: what changes in your architecture, and what doesn't?**
It changes: thread-per-request with blocking code becomes scalable for I/O-bound services, reactive and callback code becomes optional, thread pools for I/O disappear, and concurrency limits move to semaphores and connection pools. It doesn't change: CPU-bound throughput, the need for timeouts and back-pressure, data races (still your problem), downstream capacity, and the need to avoid pinning (JDK 21–23).

**58. How do virtual threads interact with `synchronized` before and after JDK 24?**
In JDK 21–23, a virtual thread that blocks inside `synchronized` (or `Object.wait`) **pins** its carrier, and the scheduler may temporarily add carriers for `wait` only. JEP 491 (JDK 24) reimplemented monitors so a virtual thread can unmount while holding or waiting for a monitor. Native frames and class initializers still pin.

**59. Explain structured concurrency and what problem it solves that CompletableFuture doesn't.**
It ties subtask lifetimes to a lexical scope: failure of one subtask cancels its siblings, cancelling the parent cancels its children, and no thread outlives the scope (`close()` waits). It gives readable blocking code, meaningful thread dumps (the scope tree), and ScopedValue inheritance. CF has no parent/child relationship, and its cancellation doesn't interrupt. History: incubator in JDK 19–20, previews in JDK 21–27 (redesigned with `open()` + `Joiner` in JDK 25, and in JDK 27 `join()` failures surface as `ExecutionException`), **final in JDK 28** (JEP 543) with no API change from 27.

**60. ScopedValue vs ThreadLocal: when would you still use ThreadLocal?**
Use ThreadLocal for per-thread **mutable** caches of expensive, non-thread-safe objects in long-lived platform threads (for example a reusable buffer or a legacy `SimpleDateFormat`), and for frameworks that need set-anywhere semantics. Use ScopedValue (final in JDK 25) for request context: it's immutable, bounded, inherited by structured subtasks without copying, and can't leak.

**61. Should frameworks still use reactive programming (Reactor, RxJava) after Loom?**
For request/response services doing blocking I/O, virtual threads give similar scalability with simpler code. Reactive still makes sense for **streaming with back-pressure**, event-driven pipelines, and operators like windowing and merging. Many teams now default to virtual threads and keep reactive only where streaming semantics matter.

**62. What's the risk of `Executors.newVirtualThreadPerTaskExecutor()` in a batch job processing 10M records?**
Unbounded concurrency: it creates 10M virtual threads, each potentially holding memory (records, buffers) and hitting downstream systems at once. Bound it with a semaphore, or submit in windows (gatherers' `mapConcurrent` in JDK 24+, or a bounded queue), and process the results as a stream.

**63. How do you debug a virtual-thread application?**
`jcmd <pid> Thread.dump_to_file -format=json` (includes virtual threads and structured scopes); JFR events (`jdk.VirtualThreadPinned`, `jdk.VirtualThreadSubmitFailed`, start and end); debuggers work as usual (virtual threads appear as threads). Metrics: scheduler parallelism and carrier usage, plus pinned durations.

**64. `Gatherers.mapConcurrent` (JDK 24): what is it, and how does it relate to virtual threads?**
It's a stream intermediate operation that applies a function concurrently using **virtual threads**, with a maximum concurrency, and **preserves encounter order**. It's an idiomatic bounded fan-out for I/O inside a stream pipeline, an alternative to `parallelStream` (which is CPU-oriented and uses the common pool).

**65. What does `ExecutorService` implementing `AutoCloseable` (JDK 19) change?**
`try (var exec = …) { … }` guarantees shutdown and waiting at the end of the block, a lightweight form of structure. `close()` waits for all tasks and interrupts them if the waiting thread is interrupted. Combined with virtual threads it gives simple "fan out, wait for all" code. It still lacks failure-driven cancellation (use structured concurrency for that).

**66. What's coming next that affects concurrency?**
Structured concurrency becomes **final in JDK 28** (JEP 543). Project Valhalla's value objects (JEP 401, preview, targeted at JDK 28) give identity-free objects: you can't synchronize on them, and they enable flatter, cache-friendlier data structures. Ongoing work continues to reduce the remaining pinning cases. Also lazy constants (`LazyConstant`, previews in JDK 25–27) replace hand-written thread-safe lazy initialization with JIT-foldable constants.

---

## G. Rapid fire
| Question | Answer |
|---|---|
| AQS state for ReentrantLock / Semaphore / CountDownLatch | hold count / permits / remaining count |
| RRWL state layout | high 16 bits read holds, low 16 bits write holds |
| TPE `ctl` bits | 3 bits runState, 29 bits workerCount |
| Rejection policy that applies back-pressure | `CallerRunsPolicy` |
| Common pool parallelism | cores − 1 |
| Thread state when waiting on `ReentrantLock.lock()` | WAITING (parked) |
| Thread state when waiting to enter `synchronized` | BLOCKED |
| Does `LockSupport.park` throw on interrupt? | no; returns with the flag set |
| Does `CompletableFuture.cancel(true)` interrupt? | no |
| Does `FutureTask.cancel(true)` interrupt? | yes |
| Biased locking | disabled in JDK 15 (JEP 374), later removed |
| Virtual threads final | JDK 21 (JEP 444) |
| `synchronized` no longer pins | JDK 24 (JEP 491) |
| ScopedValue final | JDK 25 (JEP 506) |
| Structured concurrency final | JDK 28 (JEP 543), after previews in JDK 21–27 |
| Default virtual-thread scheduler | a ForkJoinPool (FIFO), parallelism = cores |
| `ThreadLocal` hash increment | `0x61c88647` (golden ratio) |
| `ThreadLocalMap` collision strategy | open addressing, linear probing |
| What `Thread.onSpinWait()` maps to on x86 | `PAUSE` |
| Lock-free queue in the JDK | `ConcurrentLinkedQueue` (Michael-Scott) |

➡️ Next: [21 — Concurrency Timeline Java 1.0 → 28](21-Modern-Concurrency-Timeline.md)

# 14 — Virtual Threads (Project Loom): Usage and Internals

Timeline: preview in JDK 19 (JEP 425) and JDK 20 (JEP 436) → **final in JDK 21 (JEP 444)** → pinning on `synchronized` removed in **JDK 24 (JEP 491)**.

## 1. The problem they solve
Thread-per-request is the simplest server model: blocking code, readable stack traces, debuggers that work. But platform threads are scarce (thousands, each with about 1 MB of stack and an OS thread). So frameworks went **asynchronous** (callbacks, CompletableFuture, reactive), which gives scalability at the cost of readability, debuggability and profiling.

**Virtual threads make blocking cheap again.** You can have millions of them, and a blocking call in a virtual thread doesn't hold an OS thread.

```java
try (var exec = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 100_000; i++) {
        exec.submit(() -> { Thread.sleep(Duration.ofSeconds(1)); return fetch(); });  // 100k concurrent blocking tasks
    }
}   // finishes in about 1 s, not 100,000 s; with platform threads you would run out of memory or threads first
```

## 2. API
```java
Thread v1 = Thread.ofVirtual().name("worker-", 0).start(task);
Thread v2 = Thread.startVirtualThread(task);
Thread v3 = Thread.ofVirtual().unstarted(task);
ThreadFactory f = Thread.ofVirtual().name("vt-", 0).factory();
ExecutorService e = Executors.newVirtualThreadPerTaskExecutor();   // one new virtual thread per task
boolean b = Thread.currentThread().isVirtual();
```
Properties: always **daemon**, always `NORM_PRIORITY` (`setPriority` and `setDaemon(false)` are ignored or rejected), empty name by default, a single synthetic ThreadGroup, ThreadLocals supported.

## 3. How they work inside

```
         Virtual threads (Java objects; stacks live on the HEAP as "stack chunks")
   VT1    VT2    VT3    VT4    VT5    …   VT1,000,000
    │ mount        ▲ unmount (blocked on I/O / sleep / lock / queue)
    ▼              │
 ┌──────────── ForkJoinPool scheduler (FIFO mode) ─────────────┐
 │  carrier-1     carrier-2     …     carrier-N   (N = #cores) │  ← platform threads
 └─────────────────────────────────────────────────────────────┘
```
* A virtual thread = a `java.lang.VirtualThread` object + a **Continuation** (`jdk.internal.vm.Continuation`) + a scheduler.
* **Mount:** the scheduler runs the continuation on a carrier thread; its frames are copied (lazily) from the heap stack chunk onto the carrier's stack.
* **Unmount (yield):** when the virtual thread performs a blocking operation that the JDK has made Loom-aware (socket I/O, `Thread.sleep`, `LockSupport.park` → all of `java.util.concurrent`, `BlockingQueue.take`, `Future.get`, …), the JDK calls `Continuation.yield`. Frames are copied to the heap and the carrier is **freed to run another virtual thread**.
* **Resume:** when the I/O is ready (via an internal poller over epoll/kqueue/IOCP) or `unpark` is called, the virtual thread is resubmitted to the scheduler and may continue on **a different carrier**.
* Scheduler settings: `-Djdk.virtualThreadScheduler.parallelism` (default = #cores) and `-Djdk.virtualThreadScheduler.maxPoolSize` (default 256, used for temporary compensation).

```mermaid
sequenceDiagram
    participant VT as Virtual thread
    participant C as Carrier (FJP worker)
    participant P as I/O poller
    C->>VT: mount & run
    VT->>VT: socket.read() would block
    VT->>P: register interest in fd
    VT->>C: Continuation.yield → frames copied to heap
    C->>C: picks up another virtual thread
    P-->>VT: fd readable → unpark → resubmit to scheduler
    C->>VT: mount (maybe on another carrier) → read() returns
```

[`src/custom/MyVirtualThreads.java`](../src/main/java/com/javaprep/concurrency/custom/MyVirtualThreads.java) builds a working mini virtual-thread system on the **same internal `Continuation` class**: 10,000 "virtual threads" sleeping on 2 carriers, plus a demonstration of pinning.

## 4. Pinning: when a virtual thread can't unmount
| Cause | JDK 21–23 | JDK 24+ |
|---|---|---|
| blocking inside `synchronized` (or `Object.wait()`) | **pinned**: the carrier is blocked too | ✅ fixed by JEP 491: monitors no longer pin |
| a native method or foreign function on the stack | pinned | pinned |
| blocking inside a class initializer (`<clinit>`) | pinned | pinned |

With every carrier pinned, other virtual threads starve. That's the classic JDK 21 production incident: `synchronized` around a slow JDBC or HTTP call under high load. Diagnose it with the JFR event **`jdk.VirtualThreadPinned`** and, on JDK 21–23, `-Djdk.tracePinnedThreads=full`. The JDK 21–23 fix is to use `ReentrantLock` around blocking code; the long-term fix is upgrading to JDK 24+.

## 5. Best practices
| Do | Don't |
|---|---|
| use them for **I/O-bound, high-concurrency** work (servers, fan-out calls) | expect speed-ups for **CPU-bound** work (you still have N cores) |
| create one per task, since they're cheap | **pool** virtual threads (pooling exists because threads were expensive) |
| limit access to scarce resources with a **`Semaphore`** or a connection-pool size | rely on a small thread pool as an implicit limiter |
| prefer `ScopedValue` or explicit parameters for context | put large caches in ThreadLocals (millions of copies) |
| use `ReentrantLock` around blocking calls on JDK 21–23 | hold `synchronized` during I/O on JDK 21–23 |
| use structured concurrency for fan-out | leak virtual threads (they're daemon, so nothing waits for them) |

## 6. Observability
* Thread dumps that include virtual threads: `jcmd <pid> Thread.dump_to_file -format=json dump.json` (the classic `jstack` shows platform threads only).
* JFR events: `jdk.VirtualThreadStart`, `jdk.VirtualThreadEnd`, `jdk.VirtualThreadPinned`, `jdk.VirtualThreadSubmitFailed`.
* In a virtual thread, `Thread.currentThread().toString()` shows the carrier, e.g. `VirtualThread[#21]/runnable@ForkJoinPool-1-worker-3`.

## 7. Virtual vs platform threads
| | Platform | Virtual |
|---|---|---|
| Mapping | 1:1 OS thread | M:N onto carriers |
| Stack | fixed (default ~1 MB reserved) | growable stack chunks on the heap |
| Creation | ~tens of µs plus an OS call | ~µs or less, a Java object |
| Practical count | thousands | millions |
| Blocking I/O | blocks the OS thread | unmounts and frees the carrier |
| Scheduling | OS, preemptive | JDK ForkJoinPool; switches only at blocking points (no time-slice preemption) |
| Daemon / priority | configurable | always daemon / normal priority |
| Best for | CPU-bound work, long-lived background threads | I/O-bound request handling |

▶️ Code: [`src/demos/VirtualThreadsDemo.java`](../src/main/java/com/javaprep/concurrency/demos/VirtualThreadsDemo.java), [`src/custom/MyVirtualThreads.java`](../src/main/java/com/javaprep/concurrency/custom/MyVirtualThreads.java)
➡️ Next: [15 — Structured Concurrency](15-Structured-Concurrency.md)

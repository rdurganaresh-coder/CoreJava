# 08 — Executors, ExecutorService and ThreadPoolExecutor Internals

## 1. Why thread pools?
Creating a platform thread per task costs an OS call and about 1 MB of reserved stack, and gives you an **unbounded** number of threads under load. A pool **reuses** a bounded set of threads and **queues** extra work.
(Virtual threads change this for I/O-bound work: there you create one per task and **never pool them**; see [chapter 14](14-Virtual-Threads.md).)

```mermaid
classDiagram
    class Executor { <<interface>> execute(Runnable) }
    class ExecutorService { <<interface>> submit() invokeAll() invokeAny() shutdown() shutdownNow() awaitTermination() close() }
    class ScheduledExecutorService { <<interface>> schedule() scheduleAtFixedRate() scheduleWithFixedDelay() }
    Executor <|-- ExecutorService
    ExecutorService <|-- ScheduledExecutorService
    ExecutorService <|.. AbstractExecutorService
    AbstractExecutorService <|-- ThreadPoolExecutor
    ThreadPoolExecutor <|-- ScheduledThreadPoolExecutor
    ScheduledExecutorService <|.. ScheduledThreadPoolExecutor
    AbstractExecutorService <|-- ForkJoinPool
    AbstractExecutorService <|-- ThreadPerTaskExecutor
```

## 2. `ExecutorService`: every method
| Method | Description |
|---|---|
| `void execute(Runnable)` | fire and forget (from `Executor`). Exceptions go to the worker's uncaught handler |
| `Future<?> submit(Runnable)` / `submit(Runnable, T result)` / `submit(Callable<T>)` | returns a Future; **exceptions are captured** in it |
| `List<Future<T>> invokeAll(tasks)` / `invokeAll(tasks, timeout, unit)` | runs all, **waits for all**; with a time-out, unfinished ones are cancelled |
| `T invokeAny(tasks)` / `invokeAny(tasks, timeout, unit)` | returns the result of the **first successful** task and cancels the rest |
| `void shutdown()` | stop accepting tasks; queued and running tasks finish |
| `List<Runnable> shutdownNow()` | stop accepting, **interrupt** running tasks, return the queued ones that never started |
| `boolean awaitTermination(timeout, unit)` | block until terminated or time-out |
| `boolean isShutdown()` / `isTerminated()` | |
| `void close()` (19) | `ExecutorService` is `AutoCloseable`: shutdown + await; interrupts the tasks if the waiting thread is interrupted |

### Graceful shutdown pattern
```java
void shutdownAndAwait(ExecutorService pool) {
    pool.shutdown();
    try {
        if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
            pool.shutdownNow();                                  // interrupt stragglers
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) log.error("pool did not terminate");
        }
    } catch (InterruptedException e) {
        pool.shutdownNow();
        Thread.currentThread().interrupt();
    }
}
// Java 19+:  try (ExecutorService pool = …) { … }   ← close() does the same automatically
```

## 3. The `Executors` factory methods, and their traps
| Factory | Underlying configuration | Trap |
|---|---|---|
| `newFixedThreadPool(n)` | TPE(core = n, max = n, **unbounded** `LinkedBlockingQueue`) | a backlog can grow until **OutOfMemoryError** |
| `newSingleThreadExecutor()` | 1 thread, unbounded queue, wrapped so it can't be reconfigured | same |
| `newCachedThreadPool()` | core 0, max **Integer.MAX_VALUE**, `SynchronousQueue`, 60 s keep-alive | a burst can create **thousands of threads** |
| `newScheduledThreadPool(n)` | `ScheduledThreadPoolExecutor`, unbounded `DelayedWorkQueue` | max size is effectively ignored |
| `newWorkStealingPool()` | a `ForkJoinPool` with parallelism = #cores | daemon threads; async FIFO mode |
| `newVirtualThreadPerTaskExecutor()` (21) | a new virtual thread per task | don't use it to limit concurrency (use a Semaphore) |
| `newThreadPerTaskExecutor(factory)` (21) | a new thread per task from the factory | |

> Production rule (it's in many style guides, e.g. Alibaba's): construct `ThreadPoolExecutor` **directly**, with a **bounded queue**, a **named ThreadFactory** and an explicit **rejection policy**.

## 4. `ThreadPoolExecutor`: the constructor
```java
new ThreadPoolExecutor(
    int corePoolSize,                  // threads kept alive even when idle
    int maximumPoolSize,               // upper bound on threads
    long keepAliveTime, TimeUnit unit, // idle time before a non-core thread exits
    BlockingQueue<Runnable> workQueue, // where tasks wait
    ThreadFactory threadFactory,       // names, daemon status, uncaught handler
    RejectedExecutionHandler handler)  // what to do when saturated
```

### The task-submission algorithm (the most-asked interview question)
```mermaid
flowchart TD
    A["execute(task)"] --> B{"running threads < corePoolSize?"}
    B -- yes --> C["start a NEW core worker with task as its firstTask<br/>(even if other core threads are idle!)"]
    B -- no --> D{"workQueue.offer(task) succeeds?"}
    D -- yes --> E["queued; re-check: if the pool died or has 0 threads, start a worker"]
    D -- "no (queue full)" --> F{"threads < maximumPoolSize?"}
    F -- yes --> G["start a NON-core worker with task"]
    F -- no --> H["RejectedExecutionHandler.rejectedExecution()"]
```
**Counter-intuitive consequence:** threads beyond `corePoolSize` are created **only when the queue is full**. With an unbounded queue, the pool **never** grows past core, and `maximumPoolSize` is ignored.

| Queue choice | Behaviour |
|---|---|
| `SynchronousQueue` (direct hand-off) | no queuing; every task needs an idle or new thread → grows to max, then rejects |
| bounded `ArrayBlockingQueue(n)` | core threads, then queue n, then grow to max, then reject. **Recommended** |
| unbounded `LinkedBlockingQueue` | core threads only; the queue grows forever |
| `PriorityBlockingQueue` | tasks run in priority order (they must be Comparable) |

### Rejection policies
| Policy | Behaviour |
|---|---|
| `AbortPolicy` (default) | throws `RejectedExecutionException` |
| `CallerRunsPolicy` | the **submitting thread runs the task itself**: natural **back-pressure** (slows the producer) |
| `DiscardPolicy` | silently drops the task (dangerous) |
| `DiscardOldestPolicy` | drops the oldest queued task and retries |
| custom | log, add metrics, persist to a dead-letter store, … |

## 5. Internals: `ctl`, Workers, `getTask`
```java
private final AtomicInteger ctl = new AtomicInteger(ctlOf(RUNNING, 0));
// high 3 bits = runState, low 29 bits = workerCount   (so at most 2^29 - 1 ≈ 536 million threads)
RUNNING    = -1 << 29   // accept and process
SHUTDOWN   =  0 << 29   // no new tasks; process queued ones
STOP       =  1 << 29   // no new tasks, drop the queue, interrupt running ones
TIDYING    =  2 << 29   // all tasks done, workerCount 0 → terminated() hook runs
TERMINATED =  3 << 29
```
One atomic int updates the state and the count **together** with a single CAS.

```mermaid
stateDiagram-v2
    RUNNING --> SHUTDOWN : shutdown()
    RUNNING --> STOP : shutdownNow()
    SHUTDOWN --> STOP : shutdownNow()
    SHUTDOWN --> TIDYING : queue and pool empty
    STOP --> TIDYING : pool empty
    TIDYING --> TERMINATED : terminated() hook done
```

**Worker** = `extends AbstractQueuedSynchronizer implements Runnable`: it wraps its Thread and holds a **non-reentrant lock** while running a task. `shutdown()` interrupts only workers it can `tryLock()`, which are the **idle** ones; busy workers aren't interrupted.

```java
final void runWorker(Worker w) {
    Runnable task = w.firstTask;
    while (task != null || (task = getTask()) != null) {     // getTask blocks on the queue
        w.lock();
        beforeExecute(w.thread, task);                        // hook
        try { task.run(); afterExecute(task, null); }         // hook
        catch (Throwable ex) { afterExecute(task, ex); throw ex; }   // the worker dies and is replaced
        finally { task = null; w.completedTasks++; w.unlock(); }
    }
    processWorkerExit(w, …);
}
// getTask(): workQueue.poll(keepAliveTime) when (workerCount > core || allowCoreThreadTimeOut), else take();
//            returning null makes the worker exit → that's how idle non-core threads time out
```

### Tuning and monitoring methods
`setCorePoolSize`, `setMaximumPoolSize`, `setKeepAliveTime`, `allowCoreThreadTimeOut(true)`, `prestartCoreThread()`, `prestartAllCoreThreads()`, `getPoolSize()`, `getActiveCount()`, `getLargestPoolSize()`, `getTaskCount()`, `getCompletedTaskCount()`, `getQueue()`, `purge()`, `remove(Runnable)`; hooks `beforeExecute`, `afterExecute`, `terminated`.

## 6. Sizing a pool
| Workload | Formula |
|---|---|
| CPU-bound | **N_cpu** (or N_cpu + 1 to cover the odd page fault) |
| I/O-bound (blocking) | **N_cpu × (1 + wait time / compute time)**, e.g. 8 cores, 90 ms wait, 10 ms CPU → 8 × 10 = 80 |
| Little's law | threads needed ≈ **throughput × latency** (e.g. 200 req/s × 0.25 s = 50) |

Then **measure** (latency percentiles, queue depth, CPU) and adjust. For blocking I/O on Java 21+, virtual threads usually remove the sizing problem; limit downstream concurrency with a `Semaphore` or a bulkhead instead.

## 7. Exceptions in pools
| How submitted | What happens to an exception |
|---|---|
| `execute(r)` | printed by the uncaught handler; the worker **thread dies and is replaced** |
| `submit(r)` | stored in the Future; **silently lost** unless someone calls `get()` |
| scheduled periodic task | an exception **cancels all future runs** silently |

Mitigations: wrap tasks in a try/catch that logs, override `afterExecute` to inspect `Future`s, and set an `UncaughtExceptionHandler` in the ThreadFactory.

## 8. `ScheduledThreadPoolExecutor`
| Method | Semantics |
|---|---|
| `schedule(task, delay, unit)` | run once after the delay |
| `scheduleAtFixedRate(task, initialDelay, period, unit)` | start times are initialDelay, +period, +2·period… If a run takes longer than the period, the next one starts **right after** it (never concurrently) |
| `scheduleWithFixedDelay(task, initialDelay, delay, unit)` | the next start = end of the previous run + delay |
| `setRemoveOnCancelPolicy(true)` | remove cancelled tasks from the queue immediately (avoids a memory build-up) |

Internally it's a `DelayedWorkQueue` (a binary heap ordered by trigger time, with a "leader" thread doing the timed wait). Core threads only: `maximumPoolSize` has no effect.

```
fixedRate(period=100, task takes 30):   |██     |██     |██        starts every 100
fixedDelay(delay=100, task takes 30):   |██          |██          |██     start = previous end + 100
```

## 9. `ForkJoinPool` (summary; full story in [chapter 12](12-ForkJoin-Parallel-Streams.md))
Work-stealing deques per worker. `ForkJoinPool.commonPool()` has parallelism = cores − 1. It's used by parallel streams, by `CompletableFuture`'s default async executor, and (as a separate instance) as the virtual-thread scheduler.

▶️ Code: [`src/demos/ExecutorsDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ExecutorsDemo.java), [`src/demos/ScheduledDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ScheduledDemo.java). Build-your-own: [`src/custom/MyThreadPoolExecutor.java`](../src/main/java/com/javaprep/concurrency/custom/MyThreadPoolExecutor.java)
➡️ Next: [09 — Future & CompletableFuture](09-Future-CompletableFuture.md)

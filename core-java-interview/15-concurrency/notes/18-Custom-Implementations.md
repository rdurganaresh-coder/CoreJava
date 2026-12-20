# 18 — Custom Implementations: Build the Concurrency Library Yourself

Every class in [`src/custom/`](../src/main/java/com/javaprep/concurrency/custom/) re-implements a JDK concurrency component with the same design, explains each decision in comments, and **tests itself** under real contention (several runs, multiple threads). Where the JDK has the same component, the behaviour is compared directly.

```bash
cd src/custom
javac MyAQS.java && java MyAQS          # most files are standalone
# virtual threads on the JDK's internal Continuation need one extra flag:
javac --add-exports java.base/jdk.internal.vm=ALL-UNNAMED MyVirtualThreads.java
java  --add-exports java.base/jdk.internal.vm=ALL-UNNAMED MyVirtualThreads
```

| # | File | Re-implements | Key techniques | Verified by |
|---|---|---|---|---|
| 1 | [MyAQS.java](../src/main/java/com/javaprep/concurrency/custom/MyAQS.java) | `AbstractQueuedSynchronizer` + `ReentrantLock`, `Semaphore`, `CountDownLatch`, `ReentrantReadWriteLock`, `ArrayBlockingQueue` | CLH-style queue, prev-before-tail enqueue, backward scan, park/unpark, shared propagation, cancellation, Conditions, state packing (16/16 bits) | mutual exclusion (8 threads, fair and non-fair), a cancellation storm, a Condition-based bounded queue (4×4), semaphore max concurrency, latch cascade, RW exclusivity |
| 2 | [MyThreadPoolExecutor.java](../src/main/java/com/javaprep/concurrency/custom/MyThreadPoolExecutor.java) | `ThreadPoolExecutor` | `ctl` = runState + workerCount, the core → queue → max → reject algorithm, Worker as an AQS non-reentrant lock, `getTask` keep-alive, shutdown vs shutdownNow, rejection policies, hooks | **step-by-step growth/rejection trace identical to the JDK's**, 100k tasks, keep-alive shrink, worker replacement, shutdownNow |
| 3 | [MyFutures.java](../src/main/java/com/javaprep/concurrency/custom/MyFutures.java) | `FutureTask`, `CompletableFuture` | FutureTask state machine + Treiber waiter stack; CF result CAS + Treiber stack of dependents + `postComplete`, async variants, allOf/anyOf, timeouts, exception wrapping rules | **3,000 random pipelines give the same results as the JDK CompletableFuture**; push/complete race test |
| 4 | [MyLockFree.java](../src/main/java/com/javaprep/concurrency/custom/MyLockFree.java) | Treiber stack, Michael-Scott queue (`ConcurrentLinkedQueue`), `LongAdder` (Striped64) | CAS loops, tail "helping", cells + xorshift probe + reference-copy growth | 800k elements without loss or duplication, per-producer FIFO, exact sums under 8 threads |
| 5 | [MySpinLocks.java](../src/main/java/com/javaprep/concurrency/custom/MySpinLocks.java) | TAS, TTAS + back-off, Ticket, CLH, MCS locks | the trade-offs between cache traffic, fairness and NUMA | mutual exclusion and timing against ReentrantLock |
| 6 | [MyCyclicBarrier.java](../src/main/java/com/javaprep/concurrency/custom/MyCyclicBarrier.java) | `CyclicBarrier` (+ a monitor-based latch) | Generation object, broken-barrier rules, barrier action in the last arriving thread | 1,000 rounds × 4 parties, timeout and action-failure breaking |
| 7 | [MyThreadLocal.java](../src/main/java/com/javaprep/concurrency/custom/MyThreadLocal.java) | `ThreadLocal` / `ThreadLocalMap` | map stored in the Thread, open addressing, `0x61c88647` Fibonacci hashing, weak keys, `expungeStaleEntry`, `cleanSomeSlots`, resize at 2/3 | per-thread isolation, stale entries after GC, growth to 100 locals |
| 8 | [MyForkJoinPool.java](../src/main/java/com/javaprep/concurrency/custom/MyForkJoinPool.java) | `ForkJoinPool` / `RecursiveTask` | per-worker deques (LIFO own, FIFO steal), `tryUnpush`, **helping joins** | parallel sum, fib(32); shows that a fixed pool with blocking `get()` deadlocks on the same recursion |
| 9 | [MyVirtualThreads.java](../src/main/java/com/javaprep/concurrency/custom/MyVirtualThreads.java) | `VirtualThread` + scheduler | **the real `jdk.internal.vm.Continuation`**, mount/unmount, the PARKING→PARKED protocol, timer-based sleep, park-based latch, **pinning** | 10,000 threads × 1 s sleep on 2 carriers in about 1.1 s; pinned sleep runs about 4× slower |
| 10 | [MyStructuredConcurrency.java](../src/main/java/com/javaprep/concurrency/custom/MyStructuredConcurrency.java) | `StructuredTaskScope` (JDK 27 shape) + `ScopedValue` | Joiner policies, cancellation by interrupt, owner confinement, close() waits for every thread, ScopedValue inheritance | 8 scenarios: failure, race, ordered results, timeout, WrongThreadException, inheritance, owner interrupt |
| 11 | [MyDeadlockDetector.java](../src/main/java/com/javaprep/concurrency/custom/MyDeadlockDetector.java) | `ThreadMXBean.findDeadlockedThreads` | wait-for graph plus cycle detection, recovery by interrupting a victim | finds a 3-thread cycle (the JDK agrees), then recovers |

---

## 1. MyAQS: the questions an interviewer will ask
1. **Why must `node.prev` be set before the tail CAS?** Because then any node reachable from `tail` has a valid `prev` chain, so a releaser can always find waiters by scanning backwards, even while `next` links are still being written.
2. **How do you avoid lost wake-ups?** Two mechanisms. `LockSupport` permits: an unpark before the park is remembered. And the acquire loop re-checks "is my predecessor the head? then try" before every park.
3. **What makes shared mode tricky?** Several releases can race with the head changing. `doReleaseShared` loops until the head is stable, and every shared acquirer wakes its successor (propagation).
4. **Cancellation:** time-outs and interrupts mark the node CANCELLED and leave it in place. Waiters skip cancelled predecessors, and the releaser skips cancelled successors.
5. **Conditions:** add yourself to the condition queue **before** fully releasing the lock (otherwise a signal can be lost), then re-acquire with the **saved hold count**.

```
acquire:  tryAcquire? ─no→ enqueue(node) ─→ loop { pred==head && tryAcquire → setHead; return
                                                  else park }
release:  tryRelease → unparkSuccessor(head)  [backward scan if head.next is null/cancelled]
```

## 2. MyThreadPoolExecutor: the algorithm, verified
```
task 1 → pool=1 queue=0 rejected=0   (core thread)
task 2 → pool=2 queue=0 rejected=0   (core thread)
task 3 → pool=2 queue=1 rejected=0   (queued)
task 4 → pool=2 queue=2 rejected=0   (queued, queue now full)
task 5 → pool=3 queue=2 rejected=0   (non-core thread)
task 6 → pool=4 queue=2 rejected=0   (non-core thread, max reached)
task 7 → pool=4 queue=2 rejected=1   (rejected)
```
This trace is produced by **both** `MyThreadPoolExecutor` and `java.util.concurrent.ThreadPoolExecutor`, and the test asserts that the two are identical.

## 3. MyCompletableFuture: the core in 15 lines
```java
volatile Object result;                       // null = pending; AltResult = null value or exception
AtomicReference<Completion> stack;            // dependents (Treiber stack)
boolean complete(v)  { if (CAS(result, null, v)) { postComplete(); return true; } return false; }
void postComplete()  { while ((h = stack.get()) != null) if (stack.CAS(h, h.next)) h.fire(); }
void push(c)         { while (result == null) { c.next = stack.get();
                         if (stack.CAS(c.next, c)) { if (result != null) postComplete(); return; } }
                       c.fire(); }    // already complete → run now
```
The re-check after a successful push closes the race with a concurrent `complete()`. The test registers dependents while completing 200 times and confirms that none are lost.

## 4. MyVirtualThreads: the real mechanism
```
carrier loop:  vt = runQueue.take(); vt.cont.run();   // MOUNT; returns when the body yields or ends
park():        state = PARKING; Continuation.yield(SCOPE)            // UNMOUNT
after yield:   CAS(PARKING → PARKED)  else (unpark raced in) → resubmit
unpark():      PARKED → RUNNABLE + submit | PARKING → UNPARKED_WHILE_PARKING | else set permit
sleep(ms):     timer.schedule(unpark, ms); park()
pinning:       yield while holding a monitor → IllegalStateException("Pinned: MONITOR")
               → block the carrier instead (the JDK 21–23 behaviour)
```

## 5. Tips for "implement X" rounds
1. State the **invariant** and the **happens-before** edges you rely on ("the volatile state write in release publishes the critical section").
2. Always loop around waits (`while`, never `if`).
3. Decide what happens on **interrupt** and on **time-out**. Interviewers check this.
4. Keep the lock-free parts tiny, and use locks where reasoning gets hard.
5. **Test under contention:** use start latches, many iterations, invariant counters, and comparisons with the JDK. Saying "I'd also run it under jcstress" impresses at senior level.

➡️ Next: [19 — Interview Questions](19-Interview-Questions.md)

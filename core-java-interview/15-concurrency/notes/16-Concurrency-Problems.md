# 16 — Concurrency Problems: Deadlock, Livelock, Starvation, and Friends

## 1. Deadlock
Two or more threads each wait for a resource held by another, forever.

```java
// T1: synchronized (A) { synchronized (B) { … } }
// T2: synchronized (B) { synchronized (A) { … } }
```
```mermaid
flowchart LR
    T1((T1)) -- holds --> A[Lock A]
    T1 -. waits for .-> B[Lock B]
    T2((T2)) -- holds --> B
    T2 -. waits for .-> A
```
### The four Coffman conditions (all must hold)
1. **Mutual exclusion:** resources can't be shared.
2. **Hold and wait:** a thread holds one resource while waiting for another.
3. **No preemption:** resources can't be taken away.
4. **Circular wait:** a cycle in the wait-for graph.

Break **any one** and deadlock is impossible.

### Prevention techniques
| Technique | Breaks | Example |
|---|---|---|
| **Global lock ordering** | circular wait | always lock the account with the smaller id first |
| `tryLock` with time-out, back off and retry | hold-and-wait / no-preemption | `if (a.tryLock(50, ms)) { if (b.tryLock(50, ms)) …` |
| Lock coarsening (one lock) | multiple resources | at the price of concurrency |
| Open calls | hold-and-wait | never call alien or overridable methods while holding a lock |
| Lock-free structures | mutual exclusion | atomics, concurrent collections |

```java
void transfer(Account from, Account to, long amt) {
    Account first = from.id < to.id ? from : to, second = first == from ? to : from;   // ordering
    synchronized (first) { synchronized (second) { from.debit(amt); to.credit(amt); } }
}
```

### Detection
* `jstack <pid>` / `jcmd <pid> Thread.print` prints "**Found one Java-level deadlock**" with the cycle.
* Programmatic: `ManagementFactory.getThreadMXBean().findDeadlockedThreads()` covers monitors **and** ownable synchronizers (ReentrantLock). `findMonitorDeadlockedThreads()` covers monitors only.
* JFR, and APM thread-dump analysis.
* Recovery: Java can't kill threads safely, so **restart** (and fix the ordering). With `lockInterruptibly`, a watchdog can interrupt one participant.

## 2. Livelock
Threads aren't blocked but keep **reacting to each other** without progress: two people in a corridor both stepping aside the same way, or two threads that each `tryLock`, fail, release and retry in lock-step.
Fix: **randomised** back-off (jitter), or prioritisation.

## 3. Starvation
A thread never gets the resource: unfair locks under constant contention, a low priority, a reader-preferring RW lock starving writers, or a monopolised thread pool (long tasks starve short ones).
Fix: fair locks (`new ReentrantLock(true)`), bounded work, separate pools (bulkheads), timeouts.

## 4. Thread-pool deadlock (starvation deadlock)
```java
ExecutorService pool = Executors.newFixedThreadPool(2);
pool.submit(() -> pool.submit(subtask).get());   // with 2 such outer tasks, both threads wait for subtasks that can never run
```
A task waits on another task **queued in the same bounded pool**. Fix: separate pools for dependent stages, ForkJoin (which helps while joining), CompletableFuture composition without blocking, or virtual threads.

## 5. Other classic problems
| Problem | Description | Fix |
|---|---|---|
| **Priority inversion** | a high-priority thread waits for a lock held by a low-priority thread that's preempted by medium-priority threads | priority inheritance (the OS level); avoid relying on priorities |
| **Lock convoy** | many threads repeatedly queue on one hot lock; throughput collapses into context switching | shorter critical sections, striping, lock-free |
| **Thundering herd** | `notifyAll` or `signalAll` wakes everyone, but only one can proceed | separate conditions, `signal()` |
| **Lost wakeup** | a notify happens before the wait, or `notify` wakes the wrong waiter | wait in a `while` loop on a guarded condition; park/unpark permits |
| **Missed signal on interrupt** | swallowing `InterruptedException` | restore the flag |
| **Thread leak** | tasks or threads never end (unbounded executors, never-shut-down pools, futures never completed) | structured concurrency, `try-with-resources` executors, timeouts |
| **False sharing** | independent hot variables on one cache line | padding, `@Contended`, LongAdder |
| **Over-synchronization** | a giant lock serialises everything (Amdahl) | narrower locks, concurrent data structures |
| **Escaping `this`** | publishing an object from its constructor | factory methods, start threads after construction |
| **Non-atomic check-then-act** | `if (map.get(k) == null) map.put(...)` | `computeIfAbsent`/`putIfAbsent` |

## 6. A debugging toolkit
| Tool | Use |
|---|---|
| `jcmd <pid> Thread.print` / `jstack` | thread states, held locks, deadlocks |
| `jcmd <pid> Thread.dump_to_file -format=json f.json` | includes virtual threads and structured-concurrency trees |
| JFR (`jcmd <pid> JFR.start`) | `jdk.JavaMonitorEnter` (contended locks), `jdk.ThreadPark`, `jdk.VirtualThreadPinned` |
| async-profiler (`-e lock`) | lock-contention flame graphs |
| `ThreadMXBean` | CPU time per thread, deadlock detection, contention monitoring |
| **jcstress** | OpenJDK's harness for testing concurrent code and JMM behaviour |
| **Thread sanitizer-style tests** | repeat tests many times with `CountDownLatch` "start guns" to maximise interleavings |

▶️ Code: [`src/demos/DeadlockDemo.java`](../src/main/java/com/javaprep/concurrency/demos/DeadlockDemo.java) (creates, detects and avoids a deadlock), [`src/custom/MyDeadlockDetector.java`](../src/main/java/com/javaprep/concurrency/custom/MyDeadlockDetector.java) (wait-for-graph cycle detection), [`src/solutions/DiningPhilosophers.java`](../src/main/java/com/javaprep/concurrency/solutions/DiningPhilosophers.java)
➡️ Next: [17 — Concurrency Design Patterns](17-Design-Patterns.md)

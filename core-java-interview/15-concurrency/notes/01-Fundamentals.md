# 01 — Concurrency Fundamentals

## 1. Process vs thread

| | Process | Thread |
|---|---|---|
| What | A running program with its **own address space** | A path of execution **inside** a process |
| Memory | Separate heap, code, file handles | **Shares** the heap and code of its process; has its **own stack**, program counter and registers |
| Creation cost | High (fork/exec, page tables) | Lower (platform thread ≈ 1 MB of stack reserved by default, plus an OS call); **virtual thread** ≈ a few hundred bytes to a few KB |
| Communication | IPC: pipes, sockets, shared memory | Shared objects (fast, but needs synchronization) |
| Crash isolation | One process crashing doesn't kill others | An uncaught error can take down the whole JVM (e.g. OOM) |

```
        JVM process
┌──────────────────────────────────────────────────────────┐
│  HEAP (shared by all threads): objects, arrays, statics  │
│  METASPACE: classes                                       │
├──────────────┬──────────────┬──────────────┬─────────────┤
│ Thread main  │ Thread T1    │ Thread T2    │ GC threads  │
│ ┌──────────┐ │ ┌──────────┐ │ ┌──────────┐ │  JIT, …     │
│ │ stack    │ │ │ stack    │ │ │ stack    │ │             │
│ │ frames,  │ │ │ locals   │ │ │          │ │             │
│ │ locals   │ │ │          │ │ │          │ │             │
│ └──────────┘ │ └──────────┘ │ └──────────┘ │             │
│ PC register  │ PC register  │ PC register  │             │
└──────────────┴──────────────┴──────────────┴─────────────┘
```
Local variables are **thread-confined** (each thread has its own stack copy). Objects on the heap are **shared** if more than one thread holds a reference to them. That's where every concurrency bug lives.

## 2. Concurrency vs parallelism
* **Concurrency:** dealing with many things at once, structuring a program as independent tasks that *can* interleave. It's possible on one core.
* **Parallelism:** doing many things at once, actually executing simultaneously on multiple cores.

```
Concurrency on 1 core:   T1 ██░░██░░██     (time-slicing)
                         T2 ░░██░░██░░
Parallelism on 2 cores:  T1 ██████████
                         T2 ██████████
```

## 3. Why use threads?
1. **Responsiveness:** keep a UI or request thread free while slow work happens elsewhere.
2. **Throughput for I/O:** while one thread waits on the network or disk, others work. This is where virtual threads shine.
3. **CPU parallelism:** split CPU-bound work across cores (ForkJoin, parallel streams).

## 4. Amdahl's law: the limit of parallel speed-up
If a fraction **s** of the work is serial, the maximum speed-up on **N** cores is

```
Speedup(N) = 1 / ( s + (1 - s) / N )
```
| Serial fraction s | 4 cores | 16 cores | ∞ cores |
|---|---|---|---|
| 5% | 3.5× | 9.1× | 20× |
| 10% | 3.1× | 6.4× | 10× |
| 25% | 2.3× | 3.4× | 4× |

**Lesson:** locks, synchronized sections and single-threaded stages are the "serial fraction". Shrinking them matters more than adding cores. (*Gustafson's law* is the optimistic counterpart: with bigger problems, the parallel part grows.)

## 5. Thread lifecycle (`Thread.State`)

```mermaid
stateDiagram-v2
    [*] --> NEW : new Thread(r)
    NEW --> RUNNABLE : start()
    RUNNABLE --> BLOCKED : waiting to enter synchronized
    BLOCKED --> RUNNABLE : monitor acquired
    RUNNABLE --> WAITING : wait() / join() / LockSupport.park()
    WAITING --> RUNNABLE : notify() / thread ends / unpark() / interrupt()
    RUNNABLE --> TIMED_WAITING : sleep(ms) / wait(ms) / join(ms) / parkNanos()
    TIMED_WAITING --> RUNNABLE : time-out / notify / unpark / interrupt
    RUNNABLE --> TERMINATED : run() returns or throws
    TERMINATED --> [*]
```

| State | Meaning | Typical cause |
|---|---|---|
| `NEW` | created, `start()` not yet called | `new Thread(...)` |
| `RUNNABLE` | running **or ready to run**. Java doesn't distinguish "running" from "waiting for a CPU", and a thread blocked in native I/O also shows as RUNNABLE | executing code |
| `BLOCKED` | waiting to acquire an **intrinsic monitor** (`synchronized`) | lock contention |
| `WAITING` | waiting indefinitely for another thread | `wait()`, `join()`, `park()`; also `ReentrantLock.lock()`, which uses park |
| `TIMED_WAITING` | waiting with a time-out | `sleep`, `wait(ms)`, `join(ms)`, `parkNanos`, `tryLock(timeout)` |
| `TERMINATED` | finished | `run()` completed or threw |

> Interview trap: a thread waiting on `ReentrantLock.lock()` is **WAITING** (it's parked), not BLOCKED. BLOCKED is only for `synchronized`.

## 6. How threads are scheduled
* **Platform threads** (`new Thread`, executors) are **1:1** with OS threads. The OS scheduler preempts them (time slices of a few ms). A context switch costs roughly **1–10 µs** plus cache pollution.
* **Virtual threads** (Java 21) are **M:N**: millions of Java threads are multiplexed onto a small pool of carrier platform threads by a JDK scheduler (a ForkJoinPool). When a virtual thread blocks on I/O, it **unmounts** and the carrier runs another one. See [chapter 14](14-Virtual-Threads.md).
* Thread **priorities** (1–10) are only hints. Many OSes ignore them, and they have no effect on virtual threads.

```
Platform (1:1)                       Virtual (M:N)
Java T1 ─── OS thread 1              VT1 VT2 VT3 … VT1,000,000
Java T2 ─── OS thread 2                 \  |  /        (mounted when running)
Java T3 ─── OS thread 3              carrier-1  carrier-2  … carrier-N (N ≈ cores)
```

## 7. What makes concurrent code hard: the three problems
| Problem | Description | Tools |
|---|---|---|
| **Atomicity** | a compound action (`count++` = read, add, write) can interleave with another thread | `synchronized`, locks, atomics |
| **Visibility** | a write in one thread may never be seen by another (CPU caches, compiler optimisations) | `volatile`, locks, `final`, happens-before ([chapter 04](04-Java-Memory-Model.md)) |
| **Ordering** | the compiler and CPU may reorder independent instructions | happens-before edges, `volatile`, VarHandle fences |

```java
class Counter { int count; void inc() { count++; } }   // NOT thread-safe
// count++  compiles to:  getfield count → iconst_1 → iadd → putfield count
// T1 reads 5        T2 reads 5        T1 writes 6        T2 writes 6   → one increment lost
```

## 8. Thread safety: definition
> A class is **thread-safe** if it behaves correctly when accessed from multiple threads, regardless of scheduling or interleaving, **with no additional synchronization by the caller**. (*Java Concurrency in Practice*)

Ways to achieve it, from best to worst:
1. **Don't share** (thread confinement, local variables).
2. **Don't mutate** (immutable objects, `record`, `List.copyOf`).
3. **Use thread-safe building blocks** (`ConcurrentHashMap`, `AtomicLong`, `BlockingQueue`).
4. **Synchronize** access to shared mutable state (`synchronized`, `Lock`).

➡️ Next: [02 — The Thread API](02-Thread-API.md)

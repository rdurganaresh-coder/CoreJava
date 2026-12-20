# 10 — Synchronizers: CountDownLatch, CyclicBarrier, Semaphore, Phaser, Exchanger

| | Reusable? | Waits for | Built on |
|---|---|---|---|
| `CountDownLatch` | ❌ one-shot | a count to reach 0 | AQS shared |
| `CyclicBarrier` | ✅ | N parties to arrive | ReentrantLock + Condition |
| `Semaphore` | ✅ | a permit to be available | AQS shared |
| `Phaser` | ✅ dynamic parties, phases | all registered parties of the phase | own lock-free state + Treiber wait queues |
| `Exchanger` | ✅ | a partner thread | lock-free slots / arena |

## 1. `CountDownLatch`
```
main:  await() ───────────────────────────────┐ released
W1:    work ──── countDown()  (3 → 2)          │
W2:    work ────────── countDown()  (2 → 1)    │
W3:    work ─────────────── countDown() (1 → 0)┘
```
| Method | Description |
|---|---|
| `CountDownLatch(int count)` | |
| `void await()` / `boolean await(timeout, unit)` | block until the count reaches 0 (`false` on time-out); interruptible |
| `void countDown()` | decrement; at 0, release all waiters. Further calls do nothing |
| `long getCount()` | |

Uses: wait for N services to start, a **starting gun** (N workers `await` a latch of 1 that `main` counts down), tests.
AQS: `state = count`; `tryAcquireShared` returns `state == 0 ? 1 : -1`; `tryReleaseShared` CAS-decrements and returns true when it reaches 0.

## 2. `CyclicBarrier`
```
T1 ──work──► await() ┐
T2 ──work────► await()├─ all 3 arrived → barrierAction runs (in the LAST arriving thread) → all continue → barrier resets
T3 ──work──────► await()┘
```
| Method | Description |
|---|---|
| `CyclicBarrier(int parties)` / `CyclicBarrier(int parties, Runnable barrierAction)` | |
| `int await()` / `await(timeout, unit)` | returns the arrival index (parties−1 for the first arrival, 0 for the last) |
| `boolean isBroken()` | |
| `void reset()` | break the current generation and start a new one |
| `int getParties()`, `int getNumberWaiting()` | |

**Broken barrier:** if a waiting thread is interrupted, times out, or the barrier action throws, the barrier is **broken**. Every other waiter gets `BrokenBarrierException`. Internally each cycle is a `Generation` object; `reset()` or completion creates a new one.

| CountDownLatch | CyclicBarrier |
|---|---|
| one or more threads wait for **events** (countDowns) by **other** threads | N threads wait for **each other** |
| not reusable | reusable (cyclic) |
| the counting thread doesn't block | every party blocks in `await` |

## 3. `Semaphore`
A counter of **permits**: `acquire` takes one (blocking at 0), `release` returns one.

| Method | Description |
|---|---|
| `Semaphore(int permits)` / `Semaphore(int permits, boolean fair)` | |
| `acquire()` / `acquire(n)` | block, interruptibly |
| `acquireUninterruptibly()` / `(n)` | |
| `tryAcquire()` / `tryAcquire(n)` / `tryAcquire(timeout, unit)` / `tryAcquire(n, timeout, unit)` | |
| `release()` / `release(n)` | ⚠️ **no ownership**: any thread can release, even one that never acquired, and the count can exceed the initial value |
| `availablePermits()`, `drainPermits()`, `reducePermits(n)` (protected) | |
| `isFair()`, `hasQueuedThreads()`, `getQueueLength()` | |

Uses: limit concurrency to a resource (a DB pool, a downstream API) — **especially with virtual threads**, where you don't limit threads but must limit load; bounded buffers (two semaphores); a binary semaphore as a non-reentrant mutex that any thread can release.

```java
private final Semaphore permits = new Semaphore(10);
Response call(Request r) throws InterruptedException {
    permits.acquire();
    try { return client.send(r); }
    finally { permits.release(); }
}
```

## 4. `Phaser` (Java 7): a flexible, reusable barrier
| Method | Description |
|---|---|
| `Phaser()`, `Phaser(int parties)`, `Phaser(Phaser parent[, parties])` | parents form **trees** to reduce contention with many parties |
| `register()` / `bulkRegister(n)` | add parties dynamically |
| `arrive()` | arrive without waiting; returns the phase number |
| `arriveAndDeregister()` | arrive and leave |
| `arriveAndAwaitAdvance()` | like `CyclicBarrier.await()` |
| `awaitAdvance(phase)` / `awaitAdvanceInterruptibly(phase[, t, u])` | wait for a phase to end |
| `protected boolean onAdvance(int phase, int registeredParties)` | override: return `true` to **terminate** (default: terminate when parties reach 0) |
| `getPhase()`, `getRegisteredParties()`, `getArrivedParties()`, `getUnarrivedParties()`, `isTerminated()`, `forceTermination()` | |

```java
Phaser ph = new Phaser(1) {                          // "1" = main thread registered
    protected boolean onAdvance(int phase, int parties) { return phase >= 2 || parties == 0; }   // stop after 3 phases
};
for (int i = 0; i < 3; i++) { ph.register(); new Thread(() -> {
    do { doStep(); ph.arriveAndAwaitAdvance(); } while (!ph.isTerminated());
}).start(); }
ph.arriveAndDeregister();                            // main leaves
```
The state is a **single 64-bit word**: phase (31 bits), parties (16), unarrived (16), terminated (1 bit).

## 5. `Exchanger<V>`
Two threads swap objects at a rendezvous point: `V exchange(V x)` / `exchange(x, timeout, unit)`.
Classic use is **double buffering**: a producer fills buffer A while the consumer drains B, then they exchange. Under contention it uses an "arena" of slots to spread threads apart.

## 6. Which one?
```mermaid
flowchart TD
    Q[What do you need?] --> A{"wait until N events happened, once?"}
    A -- yes --> L[CountDownLatch]
    A -- no --> B{"N threads meet repeatedly at a point?"}
    B -- "fixed N" --> CB[CyclicBarrier]
    B -- "parties join / leave, multiple phases" --> P[Phaser]
    B -- no --> C{"limit concurrent access to K?"}
    C -- yes --> S[Semaphore]
    C -- no --> D{"two threads swap data?"}
    D -- yes --> E[Exchanger]
    D -- no --> F["structured fan-out with results → StructuredTaskScope / invokeAll"]
```

▶️ Code: [`src/demos/SynchronizersDemo.java`](../src/main/java/com/javaprep/concurrency/demos/SynchronizersDemo.java). Build-your-own: `MyCountDownLatch` and `MySemaphore` in [`MyAQS.java`](../src/main/java/com/javaprep/concurrency/custom/MyAQS.java), plus [`MyCyclicBarrier.java`](../src/main/java/com/javaprep/concurrency/custom/MyCyclicBarrier.java)
➡️ Next: [11 — Concurrent Collections](11-Concurrent-Collections.md)

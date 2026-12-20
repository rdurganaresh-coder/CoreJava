# 06 — AbstractQueuedSynchronizer (AQS): the Engine Under java.util.concurrent

`ReentrantLock`, `ReentrantReadWriteLock`, `Semaphore`, `CountDownLatch`, `ThreadPoolExecutor.Worker` and (formerly) `FutureTask` are all thin classes on top of **one framework** written by Doug Lea: `AbstractQueuedSynchronizer`.

## 1. The idea in one picture
```
          ┌──────────────── AQS ────────────────┐
          │ volatile int state                  │  ← meaning defined by the subclass
          │ volatile Node head, tail            │
          │                                     │
          │  head (dummy/owner)                 │
          │   ┌─────┐   ┌─────┐   ┌─────┐       │
          │   │  -  │⇄ │ T2  │⇄ │ T3  │ ◄─ tail│  ← FIFO wait queue (CLH variant), threads PARKED
          │   └─────┘   └─────┘   └─────┘       │
          └─────────────────────────────────────┘
 subclass implements:  tryAcquire / tryRelease          (exclusive)
                       tryAcquireShared / tryReleaseShared (shared)
                       isHeldExclusively               (for Conditions)
```

| Synchronizer | Meaning of `state` | Mode |
|---|---|---|
| `ReentrantLock` | 0 = free, n = hold count of the owner | exclusive |
| `Semaphore` | available permits | shared |
| `CountDownLatch` | remaining count; `acquireShared` succeeds when 0 | shared |
| `ReentrantReadWriteLock` | high 16 bits = read holds, low 16 = write holds | both |
| `ThreadPoolExecutor.Worker` | 0 unlocked / 1 locked (running a task); −1 before start | exclusive, non-reentrant |

## 2. Template methods: what the subclass writes
```java
protected boolean tryAcquire(int arg)        // exclusive: try to take; true = success
protected boolean tryRelease(int arg)        // exclusive: true = fully released → wake the next waiter
protected int     tryAcquireShared(int arg)  // < 0 fail; 0 success, no more left; > 0 success, others may succeed too
protected boolean tryReleaseShared(int arg)  // true = waiters may now acquire
protected boolean isHeldExclusively()
```
AQS provides everything else: queuing, parking, time-outs, interruption, cancellation and conditions:
`acquire`, `acquireInterruptibly`, `tryAcquireNanos`, `release`, `acquireShared`, `acquireSharedInterruptibly`, `tryAcquireSharedNanos`, `releaseShared`, `hasQueuedThreads`, `hasQueuedPredecessors`, `getQueueLength`, `ConditionObject`.

A complete lock in about 15 lines:
```java
class Mutex implements Lock {
    private static class Sync extends AbstractQueuedSynchronizer {
        protected boolean tryAcquire(int a) { if (compareAndSetState(0, 1)) { setExclusiveOwnerThread(Thread.currentThread()); return true; } return false; }
        protected boolean tryRelease(int a) { if (getState() == 0) throw new IllegalMonitorStateException(); setExclusiveOwnerThread(null); setState(0); return true; }
        protected boolean isHeldExclusively() { return getExclusiveOwnerThread() == Thread.currentThread(); }
        Condition newCondition() { return new ConditionObject(); }
    }
    private final Sync sync = new Sync();
    public void lock() { sync.acquire(1); }
    public void unlock() { sync.release(1); }
    public boolean tryLock() { return sync.tryAcquire(1); }
    public void lockInterruptibly() throws InterruptedException { sync.acquireInterruptibly(1); }
    public boolean tryLock(long t, TimeUnit u) throws InterruptedException { return sync.tryAcquireNanos(1, u.toNanos(t)); }
    public Condition newCondition() { return sync.newCondition(); }
}
```

## 3. Exclusive acquire / release flow
```mermaid
flowchart TD
    A["acquire(1)"] --> B{"tryAcquire?"}
    B -- yes --> Z[return: lock held]
    B -- no --> C["create Node(thread); CAS it onto tail<br/>(prev link set BEFORE the tail CAS)"]
    C --> D{"predecessor == head<br/>and tryAcquire?"}
    D -- yes --> E["setHead(node): node becomes the dummy head"] --> Z
    D -- no --> F{"time-out / interrupt?"}
    F -- yes --> X["cancel node, unpark successor,<br/>return false / throw"]
    F -- no --> G["LockSupport.park(this)"] --> D
    R["release(1)"] --> S{"tryRelease?"}
    S -- "true (state = 0)" --> T["unpark the first non-cancelled successor of head<br/>(scan BACKWARDS from tail if head.next is null/cancelled)"]
```
Key details:
* **Why scan from the tail?** Enqueueing sets `node.prev` and then CASes `tail`; `pred.next` is set *afterwards*. So `next` links can be briefly missing, while `prev` links are always reliable.
* **No lost wake-ups:** if the releaser unparks before the waiter parks, the waiter's permit is already set and `park()` returns at once. If the waiter enqueued after the release, its own "is my predecessor head? then try" check catches the free lock.
* **Barging:** in non-fair locks, a newly arriving thread can win `tryAcquire` before the woken head-successor gets there. The successor simply parks again. Fair locks check `hasQueuedPredecessors()` first.

## 4. Shared mode and propagation
For `CountDownLatch` and `Semaphore`, one release can let **several** waiters through. After a shared waiter acquires, it **wakes its successor** too ("propagation"), which re-checks and continues the cascade:
```
countDown() → count 0 → releaseShared → unpark T1
T1: tryAcquireShared ≥ 0 → setHead(T1) → unpark T2
T2: … → unpark T3 …   (each opens the gate for the next)
```
The JDK uses a `PROPAGATE` status (before JDK 14) or re-checks of the head (JDK 14+) so that concurrent releases are never lost while the head is changing. `MyAQS.releaseShared` handles this by looping "while the head changed, wake the head's successor again".

## 5. Cancellation (time-outs and interrupts)
A waiter that times out or is interrupted marks its node **CANCELLED** and leaves it in the queue. Others skip cancelled nodes: a waiter whose predecessor is cancelled re-links to an earlier live node, and `unparkSuccessor` skips cancelled ones. Unlinking happens lazily.

## 6. `ConditionObject`: two queues
```
 Condition queue (singly linked, only touched while holding the lock)     Sync queue
   firstWaiter → T5 → T6                                     head ⇄ T2 ⇄ T3
await():  add self to the condition queue → fullyRelease(state) → park until moved to the sync queue
          → re-acquire with the SAVED hold count → return
signal(): move firstWaiter from the condition queue to the sync queue (enqueue + maybe unpark)
```
Note `fullyRelease`: a thread holding a reentrant lock 3 times releases all 3 on `await()` and gets all 3 back afterwards.

## 7. JDK 14+ rewrite
JDK 14 (JDK-8229442) rewrote AQS. Nodes got a `status` field with a `WAITING` bit, there's a single `acquire(node, arg, shared, interruptible, timed, time)` loop, and the old `waitStatus` values (SIGNAL / CONDITION / PROPAGATE) are gone. It also spins briefly before parking and has better cancellation handling. The **public contract didn't change**. The concepts above (state, CLH queue, park/unpark, prev-link reliability) apply to both versions.

## 8. Build your own
[`src/custom/MyAQS.java`](../src/main/java/com/javaprep/concurrency/custom/MyAQS.java) implements an AQS with exclusive and shared modes, time-outs, interruption, cancellation and Conditions. On top of it, it builds `MyReentrantLock` (fair and non-fair), `MySemaphore`, `MyCountDownLatch`, `MyReadWriteLock` and a bounded blocking queue. All are stress-tested: mutual exclusion, maximum permit concurrency, latch release, writer exclusivity, and producer/consumer sums.

➡️ Next: [07 — Atomics, CAS, Lock-Free Algorithms](07-Atomics-CAS-LockFree.md)

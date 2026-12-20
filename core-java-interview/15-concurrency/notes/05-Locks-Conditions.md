# 05 — Explicit Locks: ReentrantLock, Condition, ReadWriteLock, StampedLock, LockSupport

```mermaid
classDiagram
    class Lock { <<interface>> lock() lockInterruptibly() tryLock() tryLock(t,u) unlock() newCondition() }
    class ReadWriteLock { <<interface>> readLock() writeLock() }
    class Condition { <<interface>> await() awaitNanos() awaitUntil() awaitUninterruptibly() signal() signalAll() }
    Lock <|.. ReentrantLock
    ReadWriteLock <|.. ReentrantReadWriteLock
    ReentrantReadWriteLock *-- ReadLock
    ReentrantReadWriteLock *-- WriteLock
    Lock <|.. ReadLock
    Lock <|.. WriteLock
    class StampedLock { writeLock() readLock() tryOptimisticRead() validate(stamp) tryConvertToWriteLock() }
    class AbstractQueuedSynchronizer { state; CLH queue }
    ReentrantLock ..> AbstractQueuedSynchronizer : Sync extends
    ReentrantReadWriteLock ..> AbstractQueuedSynchronizer : Sync extends
```

## 1. The `Lock` interface
| Method | Behaviour |
|---|---|
| `void lock()` | acquire, waiting as long as needed; **not** interruptible |
| `void lockInterruptibly()` | acquire unless interrupted → throws `InterruptedException` |
| `boolean tryLock()` | acquire only if free **right now**. Note: barges even on a fair lock |
| `boolean tryLock(long time, TimeUnit unit)` | wait up to a time-out; interruptible; respects fairness |
| `void unlock()` | release; throws `IllegalMonitorStateException` if not the owner |
| `Condition newCondition()` | a new wait set bound to this lock |

### The mandatory idiom
```java
lock.lock();
try {
    // critical section
} finally {
    lock.unlock();         // ALWAYS in finally; otherwise an exception leaves the lock held forever
}
```
Don't put `lock()` inside the `try`: if `lock()` itself failed, `finally` would `unlock()` a lock you don't hold.

## 2. `ReentrantLock`: every method
| Method | Description |
|---|---|
| `ReentrantLock()` / `ReentrantLock(boolean fair)` | non-fair by default |
| `lock`, `lockInterruptibly`, `tryLock`, `tryLock(t,u)`, `unlock`, `newCondition` | see above |
| `int getHoldCount()` | how many times the **current** thread holds it (0 if it doesn't) |
| `boolean isHeldByCurrentThread()` | ownership check, handy for assertions |
| `boolean isLocked()` | held by any thread |
| `boolean isFair()` | |
| `boolean hasQueuedThreads()` / `hasQueuedThread(Thread)` / `int getQueueLength()` | queue inspection (estimates) |
| `boolean hasWaiters(Condition)` / `int getWaitQueueLength(Condition)` | must hold the lock |
| `protected Thread getOwner()`, `getQueuedThreads()` | for subclasses and monitoring |

### Fair vs non-fair
| | Non-fair (default) | Fair |
|---|---|---|
| Who gets the lock on release | anyone, including a newly arriving thread (**barging**) | the longest-waiting thread (FIFO via `hasQueuedPredecessors()`) |
| Throughput | **higher**: a running thread grabbing the lock avoids a context switch | lower, often a lot lower under contention |
| Starvation | possible in theory | prevented |

```java
static final class NonfairSync extends Sync {
    final boolean initialTryLock() {                 // JDK 15+ structure
        Thread current = Thread.currentThread();
        if (compareAndSetState(0, 1)) { setExclusiveOwnerThread(current); return true; }   // barge!
        else if (getExclusiveOwnerThread() == current) { setState(getState() + 1); return true; }  // reentrant
        return false;
    }
}
// FairSync: if (!hasQueuedThreads() && compareAndSetState(0, 1)) …  ← only if nobody is waiting
```

## 3. `Condition`: multiple wait sets per lock
| Method | Description |
|---|---|
| `await()` | release the lock, wait for a signal or interrupt, re-acquire, return |
| `awaitUninterruptibly()` | ignores interrupts (sets the flag on return) |
| `long awaitNanos(long nanos)` | returns the remaining time (≤ 0 means it timed out) |
| `boolean await(long, TimeUnit)` | `false` if timed out |
| `boolean awaitUntil(Date)` | wait until a deadline |
| `signal()` | move **one** waiter to the lock's queue |
| `signalAll()` | move all waiters |

All require holding the lock (otherwise `IllegalMonitorStateException`), and you still need a **while loop** around `await()`.

```java
class BoundedBuffer<E> {
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notFull = lock.newCondition(), notEmpty = lock.newCondition();
    private final Object[] items = new Object[100]; private int putIdx, takeIdx, count;

    void put(E e) throws InterruptedException {
        lock.lock();
        try {
            while (count == items.length) notFull.await();
            items[putIdx] = e; putIdx = (putIdx + 1) % items.length; count++;
            notEmpty.signal();                 // wake exactly ONE consumer: no thundering herd
        } finally { lock.unlock(); }
    }
    @SuppressWarnings("unchecked")
    E take() throws InterruptedException {
        lock.lock();
        try {
            while (count == 0) notEmpty.await();
            E e = (E) items[takeIdx]; items[takeIdx] = null; takeIdx = (takeIdx + 1) % items.length; count--;
            notFull.signal();
            return e;
        } finally { lock.unlock(); }
    }
}
```
This is exactly how `ArrayBlockingQueue` is written.

## 4. `ReentrantReadWriteLock`
Many readers **or** one writer.

| Rule | |
|---|---|
| Readers share | any number of threads can hold the read lock if no thread holds the write lock |
| Writers are exclusive | the write lock excludes readers and other writers |
| Reentrant | both locks are reentrant (read holds are tracked per thread with a ThreadLocal-based `HoldCounter`) |
| **Downgrade allowed** | hold write → acquire read → release write: you're now a reader |
| **Upgrade NOT allowed** | holding read and calling `writeLock().lock()` **deadlocks** (it waits for all readers, including yourself) |
| Conditions | only the write lock supports `newCondition()` |
| Fairness | optional; in non-fair mode a writer at the head of the queue blocks new readers, to avoid writer starvation |

**State packing** (AQS `int state`): high 16 bits = shared (read) holds, low 16 bits = exclusive (write) reentrant count. Each count can therefore reach 65,535.

```java
rw.writeLock().lock();
try {
    data = load();
    rw.readLock().lock();          // downgrade: take read before releasing write
} finally { rw.writeLock().unlock(); }
try { use(data); } finally { rw.readLock().unlock(); }
```

Methods: `readLock()`, `writeLock()`, `getReadLockCount()`, `getReadHoldCount()`, `getWriteHoldCount()`, `isWriteLocked()`, `isWriteLockedByCurrentThread()`, `hasQueuedThreads()`, `getQueueLength()`, `isFair()`.

**When does RW help?** Only when reads clearly dominate **and** critical sections are long enough to outweigh the extra bookkeeping. For tiny critical sections, a plain lock or a `ConcurrentHashMap` is often faster.

## 5. `StampedLock` (Java 8): optimistic reads
Three modes: **write**, **read** (pessimistic) and **optimistic read** (no lock at all, validated afterwards).

| Method | Description |
|---|---|
| `long writeLock()` / `tryWriteLock()` / `writeLockInterruptibly()` | exclusive; returns a stamp |
| `long readLock()` / `tryReadLock()` / `readLockInterruptibly()` | shared |
| `long tryOptimisticRead()` | returns a stamp (0 if write-locked); **no blocking, no writes to shared memory** |
| `boolean validate(long stamp)` | `true` if no write happened since the stamp was issued |
| `unlockWrite(s)`, `unlockRead(s)`, `unlock(s)` | |
| `tryConvertToWriteLock(s)`, `tryConvertToReadLock(s)`, `tryConvertToOptimisticRead(s)` | mode conversion (upgrade possible!) |
| `asReadLock()`, `asWriteLock()`, `asReadWriteLock()` | views as `Lock` (no conditions) |

```java
class Point {
    private double x, y;
    private final StampedLock sl = new StampedLock();

    double distanceFromOrigin() {
        long stamp = sl.tryOptimisticRead();      // 1. optimistic: no lock taken
        double cx = x, cy = y;                    // 2. read into locals (may be inconsistent!)
        if (!sl.validate(stamp)) {                // 3. a writer intervened → fall back to a real read lock
            stamp = sl.readLock();
            try { cx = x; cy = y; } finally { sl.unlockRead(stamp); }
        }
        return Math.hypot(cx, cy);
    }
    void move(double dx, double dy) {
        long stamp = sl.writeLock();
        try { x += dx; y += dy; } finally { sl.unlockWrite(stamp); }
    }
}
```
⚠️ **Not reentrant** (re-locking deadlocks). **No Conditions.** Code inside an optimistic section must tolerate inconsistent reads: don't follow pointers or index arrays with values you haven't validated yet. Internally it's a **sequence lock** (a version counter whose low bits mark the write state) plus a CLH-style wait queue.

## 6. `LockSupport`: the primitive under everything
| Method | Description |
|---|---|
| `park()` / `park(Object blocker)` | block the current thread until its **permit** is available (consumes it), or until interrupt or a spurious return |
| `parkNanos(n)` / `parkUntil(deadline)` | timed |
| `unpark(Thread t)` | make t's permit available (**at most 1**: permits don't accumulate) |
| `getBlocker(Thread)` | shows in thread dumps ("parking to wait for <0x…> (a ReentrantLock$NonfairSync)") |

Key property: **`unpark` before `park` is not lost.** The permit is remembered, so the later `park` returns immediately. That removes the lost-wakeup problem `wait/notify` has, and is why every `java.util.concurrent` synchronizer (AQS, FutureTask, CompletableFuture, ForkJoin, virtual threads) is built on it. `park` doesn't throw `InterruptedException`; it just returns and leaves the flag set.

## 7. Choosing a lock
| Need | Use |
|---|---|
| Simple mutual exclusion | `synchronized` (or `ReentrantLock` on JDK 21–23 with virtual threads) |
| Try-lock / time-out / interruptible / fairness / several conditions | `ReentrantLock` |
| Read-mostly data with long reads | `ReentrantReadWriteLock` |
| Extremely read-heavy, short reads, no reentrancy needed | `StampedLock` optimistic reads |
| Simple counters or flags | atomics ([chapter 07](07-Atomics-CAS-LockFree.md)) |
| A whole structure | concurrent collections |

▶️ Code: [`src/demos/LocksDemo.java`](../src/main/java/com/javaprep/concurrency/demos/LocksDemo.java). Build-your-own: [`src/custom/MyAQS.java`](../src/main/java/com/javaprep/concurrency/custom/MyAQS.java)
➡️ Next: [06 — AbstractQueuedSynchronizer Internals](06-AQS-Internals.md)

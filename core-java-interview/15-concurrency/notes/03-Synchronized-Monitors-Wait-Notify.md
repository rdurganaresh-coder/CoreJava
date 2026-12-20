# 03 — `synchronized`, Monitors, and wait / notify

## 1. Race conditions
| Kind | Example | Fix |
|---|---|---|
| **Read-modify-write** | `count++`, `balance -= amount` | make the whole operation atomic |
| **Check-then-act** | `if (!map.containsKey(k)) map.put(k, v)`; lazy `if (instance == null) instance = new …` | atomic compound op (`putIfAbsent`) or a lock around both steps |

A **critical section** is code that touches shared mutable state and must not be executed by two threads at once.

## 2. The three forms of `synchronized`
```java
public synchronized void inc() { count++; }            // lock = this
public static synchronized void incStatic() { n++; }   // lock = Counter.class
public void inc2() {
    synchronized (lock) { count++; }                   // lock = any object you choose
}
private final Object lock = new Object();              // private lock: nobody outside can interfere
```

| Guarantee | Meaning |
|---|---|
| **Mutual exclusion** | only one thread at a time holds a given monitor |
| **Visibility** | releasing a monitor *happens-before* every later acquisition of the same monitor, so all writes before the unlock are visible after the lock |
| **Reentrancy** | a thread already holding the lock can re-enter (the hold count goes up), so a synchronized method can call another synchronized method on the same object |

```java
synchronized void outer() { inner(); }   // fine: same thread, hold count 1 → 2 → 1 → 0
synchronized void inner() { }
```

**Static and instance locks are different locks.** A thread inside `static synchronized a()` doesn't block a thread inside the instance method `synchronized b()`.

### Bytecode
```
synchronized block   →  monitorenter / monitorexit  (plus a hidden exception handler that does monitorexit)
synchronized method  →  ACC_SYNCHRONIZED flag; the JVM enters and exits the monitor around the call
```
The lock is **always released**, even when an exception is thrown.

## 3. Monitor internals in HotSpot (how a lock really works)

Every object has a **header** whose first word is the **mark word**. Its lock bits say whether the object is locked and how.

```
Mark word (64-bit, simplified)
┌──────────────────────────────────────────────────────┬─────┐
│ identity hash, GC age                                │ 01  │ unlocked
│ (lightweight: owner thread recorded in lock-stack)   │ 00  │ fast-locked  (no contention)
│ pointer to ObjectMonitor (heavyweight)               │ 10  │ inflated     (contention / wait)
│ GC forwarding                                        │ 11  │ marked
└──────────────────────────────────────────────────────┴─────┘
```

```mermaid
flowchart LR
    U[Unlocked] -- "CAS by T1, no contention" --> L["Lightweight / fast lock<br/>(CAS on mark word, no OS involvement)"]
    L -- "T2 contends, or wait() is called,<br/>or identity hash needed" --> I["Inflated monitor<br/>ObjectMonitor: owner, EntryList, WaitSet,<br/>recursions; may spin, then park"]
    L -- "T1 exits" --> U
    I -- "deflated later by the JVM<br/>when idle" --> U
```
* **Biased locking** (cheap re-locking by the same thread) was deprecated and disabled in **JDK 15 (JEP 374)**, then removed. Modern apps rarely benefit from it.
* Uncontended locking is one CAS: **tens of nanoseconds**. Contended locking may spin briefly, then **park** the thread in the OS, which costs microseconds and a context switch.
* An `ObjectMonitor` keeps: `_owner`, `_recursions`, an **entry list** (threads BLOCKED trying to enter) and a **wait set** (threads that called `wait()`).

```
            ┌───────────── ObjectMonitor ─────────────┐
 BLOCKED    │  EntryList: T3 → T4                      │
 threads ──►│  Owner: T1   (recursions = 1)            │
            │  WaitSet:  T2  (called wait())           │◄── notify() moves T2 to EntryList
            └──────────────────────────────────────────┘
```

## 4. `wait()`, `notify()`, `notifyAll()`

Defined on `Object`, because **every object is a monitor**.

| Method | Rules |
|---|---|
| `wait()` / `wait(ms)` / `wait(ms, ns)` | must hold the object's monitor (else `IllegalMonitorStateException`). **Atomically releases the monitor** and enters the wait set. On wake-up, re-acquires the monitor before returning. Throws `InterruptedException` |
| `notify()` | wakes **one arbitrary** thread in the wait set (it moves to the entry list; it still has to re-acquire the lock) |
| `notifyAll()` | wakes **all** waiting threads; they compete for the lock |

### The golden rule: always wait in a loop
```java
synchronized (lock) {
    while (!condition) {      // WHILE, never IF
        lock.wait();
    }
    // condition is true AND we hold the lock
}
```
Why a loop:
1. **Spurious wake-ups**: the JVM spec allows `wait()` to return without a notify.
2. **Stolen conditions**: between being notified and re-acquiring the lock, another thread may have consumed the item.
3. With `notifyAll()`, every waiter wakes up, but only some of them can proceed.

### `notify()` vs `notifyAll()`
Use `notify()` only when **all waiters wait for the same condition** and **any one of them can make progress**. When producers and consumers share one monitor, `notify()` can wake the wrong kind of thread (a producer wakes another producer) and everyone sleeps forever. That's a lost wakeup and a deadlock. When in doubt, use `notifyAll()`, or better, `ReentrantLock` with **two Conditions** (`notFull`, `notEmpty`).

### `sleep` vs `wait`
| | `Thread.sleep(ms)` | `obj.wait()` |
|---|---|---|
| Class | `Thread` (static) | `Object` |
| Needs a lock? | no | **yes**, must hold `obj`'s monitor |
| Releases locks? | **no** | releases **only** `obj`'s monitor |
| Woken by | time-out, interrupt | notify / notifyAll / time-out / interrupt / spurious |
| Purpose | pause | wait for a condition |

### Classic example: a bounded buffer with wait/notifyAll
```java
class BoundedBuffer<T> {
    private final Object[] items; private int head, tail, count;
    BoundedBuffer(int cap) { items = new Object[cap]; }

    public synchronized void put(T x) throws InterruptedException {
        while (count == items.length) wait();          // full
        items[tail] = x; tail = (tail + 1) % items.length; count++;
        notifyAll();                                   // wake consumers (and producers, harmlessly)
    }
    @SuppressWarnings("unchecked")
    public synchronized T take() throws InterruptedException {
        while (count == 0) wait();                     // empty
        T x = (T) items[head]; items[head] = null; head = (head + 1) % items.length; count--;
        notifyAll();
        return x;
    }
}
```

## 5. Lock best practices
* Lock on a **private final** object, not `this` or a class literal, so that outside code can't take your lock and cause a deadlock.
* **Never** synchronize on: string literals (interned and shared JVM-wide), boxed primitives (`Integer` caching), or a field that gets reassigned.
* Keep critical sections **short**: no I/O, no remote calls, no callbacks to unknown code while holding a lock.
* Document which lock guards which fields (`@GuardedBy("lock")`).

## 6. `synchronized` vs `ReentrantLock` (summary; details in chapter 05)
| | `synchronized` | `ReentrantLock` |
|---|---|---|
| Syntax | block or method, released automatically | explicit `lock()` / `unlock()` in `finally` |
| Try or time-out | ❌ | `tryLock()`, `tryLock(timeout)` |
| Interruptible wait for the lock | ❌ | `lockInterruptibly()` |
| Fairness | ❌ | optional fair mode |
| Multiple conditions | one wait set | many `Condition`s |
| Monitoring | limited | `getQueueLength`, `isLocked`, `getHoldCount` |
| Virtual threads (JDK 21–23) | **pins** the carrier when blocking inside | doesn't pin |
| Performance | comparable today | comparable |

▶️ Code: [`src/demos/SynchronizedDemo.java`](../src/main/java/com/javaprep/concurrency/demos/SynchronizedDemo.java)
➡️ Next: [04 — The Java Memory Model](04-Java-Memory-Model.md)

# 07 — Atomics, CAS, LongAdder, VarHandles and Lock-Free Algorithms

## 1. Compare-And-Swap (CAS)
```
boolean CAS(address, expected, newValue):     ← ONE atomic CPU instruction
    if (*address == expected) { *address = newValue; return true; }
    return false;
x86: LOCK CMPXCHG      ARMv8.1: CAS / CASAL      older ARM: LDXR/STXR (load-linked / store-conditional) loop
```
The optimistic **retry loop** behind every atomic update:
```java
int current, next;
do {
    current = value.get();
    next = current + 1;
} while (!value.compareAndSet(current, next));   // someone changed it → retry with the fresh value
```
* **Lock-free:** some thread always makes progress, because a CAS failure means another thread succeeded.
* No blocking, no context switches, no deadlock. Under **heavy contention**, though, CAS loops waste CPU on retries and cache-line ping-pong (see LongAdder below).

## 2. `AtomicInteger` / `AtomicLong`: every method
| Method | Returns | Notes |
|---|---|---|
| `get()` / `set(v)` | | volatile semantics |
| `lazySet(v)` / `setRelease(v)` | | release store: cheaper, visible "soon" |
| `getPlain` / `setPlain`, `getOpaque` / `setOpaque`, `getAcquire` | | Java 9 memory modes |
| `getAndSet(v)` | old | |
| `compareAndSet(expect, update)` | boolean | the CAS |
| `compareAndExchange(expect, update)` (9) | witness value | returns the actual value seen, which saves a re-read |
| `weakCompareAndSetPlain/Volatile/Acquire/Release` | boolean | may fail spuriously; for retry loops (faster on LL/SC CPUs) |
| `getAndIncrement()` / `incrementAndGet()` | old / new | `i++` vs `++i` |
| `getAndDecrement()` / `decrementAndGet()` | old / new | |
| `getAndAdd(d)` / `addAndGet(d)` | old / new | one `LOCK XADD` on x86, no loop |
| `getAndUpdate(f)` / `updateAndGet(f)` (8) | old / new | `f` may run **several times**, so it must be side-effect free |
| `getAndAccumulate(x, f)` / `accumulateAndGet(x, f)` (8) | old / new | `f(current, x)` |
| `intValue()`, `longValue()`, … | | `Number` methods |

```java
AtomicInteger hits = new AtomicInteger();
hits.incrementAndGet();
hits.updateAndGet(v -> Math.min(v * 2, 1000));     // capped doubling
hits.accumulateAndGet(5, Math::max);               // running max
```

### Other atomics
| Class | Use |
|---|---|
| `AtomicBoolean` | one-time flags: `if (started.compareAndSet(false, true)) init();` |
| `AtomicReference<V>` | swapping immutable objects atomically (copy-on-write state) |
| `AtomicIntegerArray`, `AtomicLongArray`, `AtomicReferenceArray` | element-wise atomic operations (an `AtomicInteger[]` would add an object per slot) |
| `AtomicIntegerFieldUpdater`, `AtomicLongFieldUpdater`, `AtomicReferenceFieldUpdater` | atomic operations on a **volatile field** of many objects without an AtomicX object per instance (memory-saving; superseded by VarHandle) |
| `AtomicStampedReference<V>` | reference plus an int **version**, to solve ABA |
| `AtomicMarkableReference<V>` | reference plus a boolean mark (logical deletion in lock-free lists) |

## 3. The ABA problem
```
T1 reads top = A          (plans: CAS(top, A, A.next))
T2 pops A, pops B, pushes A back     → top is A again, but A.next is now different!
T1: CAS(top, A, B) succeeds → B was already popped → the stack is corrupted
```
Fixes: a **version stamp** (`AtomicStampedReference`: CAS on the reference *and* the stamp), never reusing nodes, or relying on GC. In Java, GC already prevents most ABA because a node can't be freed and re-allocated while T1 still holds it. But ABA still happens when **values** are reused, as in the stack of indexes in [`AtomicsDemo`](../src/main/java/com/javaprep/concurrency/demos/AtomicsDemo.java).

## 4. `LongAdder` / `LongAccumulator` (Java 8): beating contention

```
AtomicLong:  all threads CAS ONE variable → cache line bounces between cores, CAS failures pile up

LongAdder (Striped64):
            base  ←── uncontended threads CAS here
            cells[] ─┬─ Cell0 (@Contended, padded to its own cache line)
                     ├─ Cell1        each thread hashes (thread probe) to a cell
                     ├─ Cell2        on CAS failure: re-hash the probe, or grow cells (up to #CPUs)
                     └─ Cell3
sum() = base + Σ cells       ← NOT an atomic snapshot (concurrent adds may or may not be counted)
```
| Method | Description |
|---|---|
| `add(x)`, `increment()`, `decrement()` | |
| `sum()`, `sumThenReset()`, `reset()` | `sum` is a moving estimate under concurrency |
| `longValue()`, `intValue()` | |
| `LongAccumulator(fn, identity)`: `accumulate(x)`, `get()` | any commutative, associative function (max, min, …) |

**Use LongAdder** for high-frequency counters and metrics (many writers, occasional reads). **Use AtomicLong** when you need `compareAndSet`, or exact read-modify-write semantics such as id generation. On a heavily contended counter, LongAdder is often **5–20× faster** (see `AtomicsDemo`). ConcurrentHashMap uses the same `CounterCell` trick for `size()`.

## 5. False sharing
Two independent variables on the **same 64-byte cache line**, written by different cores, invalidate each other constantly. Fixes: padding, `@jdk.internal.vm.annotation.Contended` (JDK internal; for your own classes it needs `-XX:-RestrictContended`), or keeping per-thread data apart.

## 6. VarHandle (Java 9): the modern atomic primitive
```java
class Node { volatile Node next; }
static final VarHandle NEXT = MethodHandles.lookup().findVarHandle(Node.class, "next", Node.class);
NEXT.compareAndSet(node, null, newNode);       // atomic on a plain field
NEXT.setRelease(node, x);                      // release store
```
VarHandles replace `sun.misc.Unsafe` and the field updaters. All Java 9+ `java.util.concurrent` classes use them. See [chapter 04](04-Java-Memory-Model.md) for the access modes.

## 7. Progress guarantees
| Term | Guarantee | Example |
|---|---|---|
| **Blocking** | a stalled thread holding a lock can stop everyone | `synchronized`, `ReentrantLock` |
| **Obstruction-free** | a thread running alone finishes | rare |
| **Lock-free** | **some** thread always makes progress | CAS loops: `AtomicInteger.incrementAndGet` on LL/SC, Treiber stack, Michael-Scott queue |
| **Wait-free** | **every** thread finishes in a bounded number of steps | `getAndAdd` on x86 (`LOCK XADD`), some queues |

## 8. Classic lock-free structures
### Treiber stack
```java
class TreiberStack<E> {
    private static class Node<E> { final E item; Node<E> next; Node(E i) { item = i; } }
    private final AtomicReference<Node<E>> top = new AtomicReference<>();
    public void push(E e) {
        Node<E> n = new Node<>(e);
        do { n.next = top.get(); } while (!top.compareAndSet(n.next, n));
    }
    public E pop() {
        Node<E> old, next;
        do { old = top.get(); if (old == null) return null; next = old.next; } while (!top.compareAndSet(old, next));
        return old.item;
    }
}
```
### Michael-Scott queue (the basis of `ConcurrentLinkedQueue`)
A dummy head node. `offer` CASes `tail.next` from null to the new node, then **swings** `tail` (any thread may help swing a lagging tail). `poll` CASes `head` forward. "Helping" is what makes it lock-free. See [`src/custom/MyLockFree.java`](../src/main/java/com/javaprep/concurrency/custom/MyLockFree.java).

▶️ Code: [`src/demos/AtomicsDemo.java`](../src/main/java/com/javaprep/concurrency/demos/AtomicsDemo.java), [`src/custom/MyLockFree.java`](../src/main/java/com/javaprep/concurrency/custom/MyLockFree.java), [`src/custom/MySpinLocks.java`](../src/main/java/com/javaprep/concurrency/custom/MySpinLocks.java)
➡️ Next: [08 — Executors & ThreadPoolExecutor](08-Executors-ThreadPoolExecutor.md)

# 04 — The Java Memory Model (JMM): Visibility, Ordering, happens-before, volatile, VarHandles

## 1. Why visibility is a problem at all

```
   Core 1                     Core 2
 ┌────────┐                 ┌────────┐
 │ regs   │                 │ regs   │      ← JIT may keep a field in a register forever
 │ store  │                 │ store  │      ← writes sit in a store buffer before reaching cache
 │ buffer │                 │ buffer │
 ├────────┤                 ├────────┤
 │ L1/L2  │  ◄── cache ──►  │ L1/L2  │      ← coherence protocol (MESI) between caches
 └───┬────┘    coherence    └───┬────┘
     └────────── L3 / RAM ──────┘
```
Without synchronization:
* the **JIT compiler** can hoist a read out of a loop (`while (!stop) {}` becomes `if (!stop) while (true) {}`);
* the **CPU** can reorder stores and loads (store buffers, out-of-order execution);
* so one thread's write may become visible to another **late, out of order, or never**.

```java
static boolean stop = false;                 // NOT volatile
// Thread A:  while (!stop) { }              // may spin forever: JIT hoisted the read
// Thread B:  stop = true;
```
Fix: `static volatile boolean stop;`. [`MemoryModelDemo.java`](../src/main/java/com/javaprep/concurrency/demos/MemoryModelDemo.java) reproduces the hang with a timeout.

## 2. Reordering example
```java
int a = 0, b = 0, x, y;
// Thread 1:  a = 1;  x = b;
// Thread 2:  b = 1;  y = a;
```
Intuitively at least one of x, y must be 1. But **x == 0 && y == 0 is allowed**: each thread's store may be reordered after its load (store buffering, which x86 permits). Only a happens-before edge, such as `volatile` on `a` and `b`, forbids it.

## 3. happens-before (HB): the rules
If action **A happens-before B**, then A's effects are visible to B, and A appears ordered before B. The JMM defines HB as the transitive closure of these rules:

| # | Rule | Edge |
|---|---|---|
| 1 | **Program order** | each action in a thread HB every later action in that same thread |
| 2 | **Monitor lock** | unlock of monitor M HB every later lock of M |
| 3 | **Volatile** | a write to volatile v HB every later read of v that sees it |
| 4 | **Thread start** | `t.start()` HB every action in t |
| 5 | **Thread termination** | every action in t HB another thread's return from `t.join()` (or `isAlive()` returning false) |
| 6 | **Interruption** | `t.interrupt()` HB the interrupted thread detecting it |
| 7 | **Finalizer** | the end of a constructor HB the start of `finalize()` |
| 8 | **Transitivity** | A HB B and B HB C ⇒ A HB C |

`java.util.concurrent` adds more: placing an item in a `BlockingQueue` HB taking it; `executor.submit()` HB task execution; task completion HB `future.get()` returning; `countDown()` HB `await()` returning; `Lock.unlock()` HB `lock()`; `CompletableFuture.complete()` HB dependent actions.

```mermaid
sequenceDiagram
    participant T1
    participant V as volatile ready
    participant T2
    T1->>T1: data = 42   (plain write)
    T1->>V: ready = true (volatile write = RELEASE)
    V->>T2: T2 reads ready == true (volatile read = ACQUIRE)
    T2->>T2: reads data → guaranteed 42
```
This **piggybacking** works because of program order plus the volatile rule plus transitivity.

## 4. `volatile` in detail
| Guarantees | Doesn't guarantee |
|---|---|
| **Visibility**: a read always sees the latest write in the synchronization order | **Atomicity of compound actions**: `volatileCount++` still loses updates |
| **Ordering**: no reordering of normal accesses across a volatile write (release) or read (acquire); volatile accesses are sequentially consistent | mutual exclusion |
| **Atomic 64-bit** reads and writes for `long`/`double` (no word tearing) | |

Typical implementation on x86: a volatile store is a `mov` followed by a `lock addl` (StoreLoad fence); a volatile load is a plain `mov`, because x86 already orders loads. ARM and POWER need explicit barriers (`ldar`/`stlr` on ARMv8).

**Use volatile for:** status flags, one-writer/many-reader values, and publishing immutable objects. **Don't** use it for counters or invariants spanning several variables.

## 5. `final` fields: safe initialisation
The JMM guarantees that once a constructor finishes, any thread that sees a reference to the object sees the **correct values of its `final` fields** (and of everything reachable through them, as initialised in the constructor), **even without synchronization**, provided `this` didn't escape during construction.

```java
final class Point { final int x, y; Point(int x, int y) { this.x = x; this.y = y; } }   // safely shareable
```
❌ Letting `this` escape: registering a listener or starting a thread **inside the constructor** can expose a half-built object.

## 6. Safe publication idioms
An object is safely published, meaning other threads see its fully constructed state, if the reference is:
1. initialised from a **static initializer** (class initialisation is synchronized by the JVM);
2. stored in a **volatile** field or an `AtomicReference`;
3. stored in a **final** field of a properly constructed object;
4. stored in a field **guarded by a lock**;
5. put into a **thread-safe collection** (`ConcurrentHashMap`, `BlockingQueue`, `CopyOnWriteArrayList`, …).

## 7. Double-checked locking: broken vs correct
```java
// ❌ BROKEN (pre-Java 5 and without volatile): another thread may see a non-null but half-constructed object,
// because "instance = new Singleton()" = allocate → write reference → run constructor (reorderable)
class Singleton {
    private static Singleton instance;
    static Singleton get() {
        if (instance == null) synchronized (Singleton.class) {
            if (instance == null) instance = new Singleton();
        }
        return instance;
    }
}

// ✅ CORRECT: volatile forbids publishing the reference before construction completes
private static volatile Singleton instance;
static Singleton get() {
    Singleton r = instance;                  // one volatile read on the fast path
    if (r == null) synchronized (Singleton.class) {
        r = instance;
        if (r == null) instance = r = new Singleton();
    }
    return r;
}

// ✅ BEST for static singletons: initialization-on-demand holder (lazy, thread-safe, no volatile)
class Lazy { private static class Holder { static final Lazy I = new Lazy(); } static Lazy get() { return Holder.I; } }
// or an enum singleton:  enum Singleton { INSTANCE; }
```

## 8. Word tearing and `long`/`double`
A non-volatile `long` or `double` write **may** be split into two 32-bit writes on some 32-bit JVMs, so a reader can see half old and half new. Every modern 64-bit JVM writes them atomically, but the spec only guarantees it for **volatile** ones.

## 9. VarHandle access modes (Java 9): weaker-than-volatile tools
```java
static final VarHandle COUNT;
static { try { COUNT = MethodHandles.lookup().findVarHandle(Counter.class, "count", int.class); }
         catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); } }
```
| Mode | Methods | Guarantee | Use |
|---|---|---|---|
| Plain | `get`, `set` | like a normal field | single thread |
| Opaque | `getOpaque`, `setOpaque` | eventually visible; no reordering of accesses to *this* variable | progress flags, statistics |
| Release/Acquire | `setRelease`, `getAcquire` | the one-way fences of the volatile rule, without full sequential consistency | producer/consumer handoff, lock implementations; cheaper on ARM |
| Volatile | `getVolatile`, `setVolatile` | same as `volatile` | |
| Atomic | `compareAndSet`, `compareAndExchange`, `weakCompareAndSet*`, `getAndAdd`, `getAndSet`, `getAndBitwiseOr`… | atomic read-modify-write | lock-free algorithms (the JDK's own `AtomicInteger` uses them) |
| Fences | `VarHandle.fullFence()`, `acquireFence()`, `releaseFence()`, `loadLoadFence()`, `storeStoreFence()` | explicit barriers | expert use only |

`AtomicInteger` and `ConcurrentHashMap` are built on these primitives (formerly on `sun.misc.Unsafe`).

## 10. Summary
* **Data race:** two threads access the same variable, at least one writes, and there's **no HB ordering** between them. Programs with data races can see stale, reordered or "out of thin air"-looking values (the last one is prohibited for most cases, but don't rely on it).
* **Correctly synchronized programs** (no data races) behave as if **sequentially consistent**: that's the JMM's DRF-SC guarantee. Aim for that and you never have to reason about reordering.

▶️ Code: [`src/demos/MemoryModelDemo.java`](../src/main/java/com/javaprep/concurrency/demos/MemoryModelDemo.java)
➡️ Next: [05 — Locks, Conditions, ReadWriteLock, StampedLock](05-Locks-Conditions.md)

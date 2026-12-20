# 11 — Concurrent Collections (Concurrency View)

> The companion **Java Collections** pack covers the data-structure internals in depth: ConcurrentHashMap treeification, cooperative resize, CopyOnWriteArrayList, skip lists. This chapter focuses on **how to use them for concurrency**.

## 1. Choosing a thread-safe collection
| Need | Use | Why |
|---|---|---|
| Map, high concurrency | `ConcurrentHashMap` | CAS on empty bins, `synchronized` per bin, lock-free reads |
| Sorted concurrent map/set | `ConcurrentSkipListMap/Set` | lock-free skip list, O(log n) |
| Concurrent Set | `ConcurrentHashMap.newKeySet()` | |
| List, reads ≫ writes | `CopyOnWriteArrayList` | snapshot iteration, lock-free reads |
| Non-blocking FIFO | `ConcurrentLinkedQueue` / `ConcurrentLinkedDeque` | Michael-Scott lock-free |
| Producer-consumer with back-pressure | `ArrayBlockingQueue` / `LinkedBlockingQueue` | blocking `put`/`take` |
| Hand-off (zero capacity) | `SynchronousQueue` | each `put` waits for a `take` |
| Producer waits until consumed | `LinkedTransferQueue.transfer()` | |
| Priority work queue | `PriorityBlockingQueue` | unbounded heap |
| Delayed jobs | `DelayQueue<E extends Delayed>` | heap plus "leader" timed waiting |
| Both ends, blocking | `LinkedBlockingDeque` | work-stealing style |

## 2. `BlockingQueue`: the method matrix
| | Throws | Special value | **Blocks** | Times out |
|---|---|---|---|---|
| Insert | `add(e)` | `offer(e)` → false | `put(e)` | `offer(e, t, u)` |
| Remove | `remove()` | `poll()` → null | `take()` | `poll(t, u)` |
| Examine | `element()` | `peek()` | — | — |

Plus `remainingCapacity()`, `drainTo(c)`, `drainTo(c, max)`. Nulls are always rejected, because null is `poll()`'s "empty" signal.

`TransferQueue` adds: `transfer(e)` (block until a consumer receives it), `tryTransfer(e[, t, u])`, `hasWaitingConsumer()`, `getWaitingConsumerCount()`.
`BlockingDeque` adds: `putFirst/putLast`, `takeFirst/takeLast`, `offerFirst(e, t, u)`, …

## 3. Producer-consumer: the canonical pattern
```java
BlockingQueue<Order> queue = new ArrayBlockingQueue<>(1_000);     // BOUNDED → back-pressure
// producer
queue.put(order);                                                  // blocks while full
// consumer
while (!Thread.currentThread().isInterrupted()) {
    Order o = queue.take();                                        // blocks while empty
    process(o);
}
// shutdown: interrupt consumers, or put a "poison pill" (a sentinel object) per consumer
```
Happens-before: everything a producer did before `put(x)` is visible to the consumer after `take()` returns x.

## 4. Atomic compound operations: use them, don't reinvent them
```java
ConcurrentHashMap<String, LongAdder> hits = new ConcurrentHashMap<>();
hits.computeIfAbsent(url, k -> new LongAdder()).increment();       // atomic create plus cheap increment

map.merge(word, 1, Integer::sum);                                  // atomic read-modify-write
map.putIfAbsent(k, v);  map.replace(k, oldV, newV);  map.remove(k, v);   // CAS-like operations
```
❌ `if (!map.containsKey(k)) map.put(k, v);` is a race even on a ConcurrentHashMap: each call is atomic, the pair isn't.
⚠️ `computeIfAbsent` runs your function **while holding the bin lock**, so keep it fast, and never modify the same map inside it.

## 5. Iteration semantics
| Collection | Iterator |
|---|---|
| `HashMap`, `ArrayList` (non-concurrent) | **fail-fast** (ConcurrentModificationException, best effort) |
| `ConcurrentHashMap`, `ConcurrentLinkedQueue`, skip lists | **weakly consistent**: never throw; may or may not show concurrent changes |
| `CopyOnWriteArrayList/Set` | **snapshot**: sees the array as it was when the iterator was created |
| `Collections.synchronizedList` | fail-fast; **you must** `synchronized (list) { iterate }` |

## 6. Synchronized wrappers vs concurrent collections
`Collections.synchronizedMap(m)` uses one lock for everything. It's simple, correct for single calls, poor under contention, and needs manual locking for iteration and compound actions. Prefer `ConcurrentHashMap`. Also remember that `Hashtable` and `Vector` are legacy.

▶️ Code: [`src/demos/ConcurrentCollectionsDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ConcurrentCollectionsDemo.java)
➡️ Next: [12 — ForkJoin & Parallel Streams](12-ForkJoin-Parallel-Streams.md)

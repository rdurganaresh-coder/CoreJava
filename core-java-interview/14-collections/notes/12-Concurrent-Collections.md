# 12 — Concurrent Collections (`java.util.concurrent`)

## 1. Three ways to get thread-safety
| Approach | Example | Pros | Cons |
|----------|---------|------|------|
| Legacy synchronized | `Vector`, `Hashtable` | simple | one lock, slow, compound ops unsafe |
| Synchronized wrappers | `Collections.synchronizedMap(m)` | works with any collection | same as above; manual lock for iteration |
| **Concurrent collections** | `ConcurrentHashMap`, `CopyOnWriteArrayList`, `BlockingQueue` | fine-grained / lock-free, atomic compound ops | some semantic differences (no nulls, weakly consistent iterators) |

```mermaid
graph TD
    CC[java.util.concurrent]
    CC --> CHM[ConcurrentHashMap]
    CC --> CSLM[ConcurrentSkipListMap / Set]
    CC --> COW[CopyOnWriteArrayList / Set]
    CC --> CLQ[ConcurrentLinkedQueue / Deque]
    CC --> BQ[BlockingQueue]
    BQ --> ABQ[ArrayBlockingQueue]
    BQ --> LBQ[LinkedBlockingQueue]
    BQ --> PBQ[PriorityBlockingQueue]
    BQ --> DQ[DelayQueue]
    BQ --> SQ[SynchronousQueue]
    BQ --> LTQ[LinkedTransferQueue]
    BQ --> LBD[LinkedBlockingDeque]
```

## 2. ConcurrentHashMap

### Java 7: segment locking
Table split into 16 **Segments** (each a mini-Hashtable with its own `ReentrantLock`) → up to 16 writers in parallel.

### Java 8+: CAS + bucket-level synchronized
```
table:  [0] [1] [2] [3] ... [n-1]
          │       │
          │       └─ thread B: synchronized(head of bucket 2) → append
          └─ thread A: bucket empty → CAS(null → newNode)  (lock-free)

get(): no locking at all (volatile reads)
resize: multiple threads help transfer buckets (ForwardingNode markers)
size(): uses CounterCell[] (like LongAdder) to avoid contention
```

### Key properties
* **No null keys or values** (null would be ambiguous: "absent" vs "mapped to null").
* Iterators are **weakly consistent** — no `ConcurrentModificationException`.
* Atomic compound methods: `putIfAbsent`, `computeIfAbsent`, `compute`, `merge`, `replace(k, old, new)`, `remove(k, v)`.

### Extra methods
| Method | Description |
|--------|-------------|
| `mappingCount()` | `long` size (prefer over `size()`) |
| `forEach(parallelismThreshold, BiConsumer)` | parallel bulk op |
| `search(threshold, BiFunction)` | returns first non-null result |
| `reduce(threshold, transformer, reducer)` / `reduceValues`, `reduceKeys`… | parallel reduce |
| `keySet(defaultValue)` | set view that adds with default |
| `ConcurrentHashMap.newKeySet()` | thread-safe Set |

```java
ConcurrentHashMap<String, Integer> counts = new ConcurrentHashMap<>();
// ❌ race: if (!m.containsKey(k)) m.put(k, 1); else m.put(k, m.get(k) + 1);
counts.merge("apple", 1, Integer::sum);                 // ✅ atomic
counts.computeIfAbsent("list", k -> 0);
```

## 3. CopyOnWriteArrayList / CopyOnWriteArraySet
* Every write (`add`, `set`, `remove`) **copies the whole array** under a lock; reads are lock-free on a volatile array.
* Iterator = **snapshot**; never throws CME; `iterator.remove()` unsupported.
* ✅ Great when **reads ≫ writes**: listener lists, config, caches. ❌ Terrible for write-heavy lists.
* Extra methods: `addIfAbsent(e)`, `addAllAbsent(c)`.

```
write: lock → copy [a,b,c] → [a,b,c,d] → swap reference → unlock
reader threads keep iterating the old array safely
```

## 4. BlockingQueue — producer/consumer

| Operation | Throws | Special value | **Blocks** | Times out |
|-----------|--------|---------------|-----------|-----------|
| Insert | `add(e)` | `offer(e)` | **`put(e)`** | `offer(e, time, unit)` |
| Remove | `remove()` | `poll()` | **`take()`** | `poll(time, unit)` |
| Examine | `element()` | `peek()` | — | — |

Other: `remainingCapacity()`, `drainTo(Collection)`, `drainTo(Collection, max)`.

| Implementation | Bounded | Structure | Notes |
|---|---|---|---|
| `ArrayBlockingQueue` | ✅ fixed | array | one lock, optional fairness |
| `LinkedBlockingQueue` | optional (default `Integer.MAX_VALUE`) | linked nodes | two locks (put/take) → higher throughput |
| `PriorityBlockingQueue` | ❌ | heap | priority order |
| `DelayQueue` | ❌ | heap of `Delayed` | element available after its delay |
| `SynchronousQueue` | capacity 0 | — | hand-off: each `put` waits for a `take` |
| `LinkedTransferQueue` | ❌ | linked | `transfer()` waits for consumer |
| `LinkedBlockingDeque` | optional | linked | blocking at both ends (work stealing) |

```mermaid
sequenceDiagram
    participant P as Producer
    participant Q as ArrayBlockingQueue(2)
    participant C as Consumer
    P->>Q: put(1)
    P->>Q: put(2)
    P->>Q: put(3) — blocks (full)
    C->>Q: take() → 1
    Q-->>P: unblocked, 3 inserted
```

## 5. Non-blocking queues
`ConcurrentLinkedQueue`, `ConcurrentLinkedDeque` — lock-free (Michael-Scott CAS algorithm), unbounded; `size()` is O(n).

## 6. ConcurrentSkipListMap / ConcurrentSkipListSet
Concurrent **sorted** map/set (concurrent TreeMap). Skip list = layered linked lists → expected O(log n), lock-free CAS.
```
L3: head ───────────────────────► 50 ──────────► null
L2: head ────────► 20 ──────────► 50 ──► 70 ───► null
L1: head ─► 10 ─► 20 ─► 30 ─► 40 ─► 50 ─► 60 ─► 70 ─► null
```

## 7. Which one?
| Need | Use |
|------|-----|
| Concurrent map | `ConcurrentHashMap` |
| Concurrent sorted map | `ConcurrentSkipListMap` |
| Concurrent set | `ConcurrentHashMap.newKeySet()` |
| Read-mostly list | `CopyOnWriteArrayList` |
| Producer–consumer | `LinkedBlockingQueue` / `ArrayBlockingQueue` |
| Non-blocking queue | `ConcurrentLinkedQueue` |
| Scheduled / delayed tasks | `DelayQueue` |

▶️ Code: [`src/demos/ConcurrentDemo.java`](../src/main/java/com/javaprep/collections/demos/ConcurrentDemo.java)
➡️ Next: [13 — Immutable & Sequenced Collections](13-Immutable-and-Sequenced-Collections.md)

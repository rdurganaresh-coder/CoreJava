# 19 — Senior / Lead / Architect Interview Questions (10+ Years)

At 10+ years, interviewers rarely ask "what is a HashMap?". They ask **why** it was designed that way, **what breaks in production**, **how you'd choose between options under real constraints**, and **how you'd design a component** on top of collections. The answers below are written the way a strong senior candidate would give them: the mechanism, then the trade-off, then the production experience.

**Sections**
- [A. Internals at depth](#a-internals-at-depth-110)
- [B. Concurrency & the Java Memory Model](#b-concurrency--the-java-memory-model-1122)
- [C. Performance, memory & GC](#c-performance-memory--gc-2332)
- [D. Low-level design scenarios](#d-low-level-design-scenarios-3342)
- [E. Production incidents & debugging](#e-production-incidents--debugging-4352)
- [F. API design, code review & modern Java](#f-api-design-code-review--modern-java-5362)
- [G. Rapid-fire round](#g-rapid-fire-round)
- [H. Treeification & Java 21–27 features](#h-treeification--java-2127-features-6374)

---

## A. Internals at depth (1–10)

### 1. Walk me through `HashMap.put` from `hashCode()` to resize. Where are the design trade-offs?
1. `hash = h ^ (h >>> 16)` folds the high bits into the low bits, because the index uses only the low bits (`(n-1) & hash`).
2. A power-of-two table makes the index a bitmask (no division), and lets a resize split each bin into lo/hi lists with a single bit test, without calling `hashCode()` again (the hash is cached in the node).
3. The node is compared by `hash ==`, then `==`, then `equals`, so the cheapest checks come first.
4. Java 8+ inserts at the **tail** and keeps order during the split. That removed the Java 7 resize cycle.
5. A bin turns into a red-black tree at 8 nodes, but only if the capacity is ≥ 64. Otherwise a resize is cheaper and usually fixes the problem.
6. The load factor of 0.75 is a balance between memory and chain length. With a good hash, bin sizes follow a Poisson distribution with λ ≈ 0.5.

**Trade-offs:** power-of-two sizing depends on good hash spreading, while prime sizes tolerate bad hashes but need a slow modulo. Chaining makes deletion simple, while open addressing is more cache-friendly but needs tombstones. Treeification costs memory (TreeNode is about 2× a Node) but limits the worst case to O(log n).

### 2. Why does a tree bin work even for keys that aren't Comparable?
`TreeNode` orders by hash first. On a hash tie it uses `compareTo` only when both keys are the same Comparable class (`comparableClassFor`). Otherwise `tieBreakOrder` compares class names and then `identityHashCode`. Lookups for non-comparable keys with identical hashes may then have to search both subtrees (`find` recurses), so the worst case degrades towards O(n) for that bin. That's one more reason good `hashCode()` implementations matter.

### 3. Explain ConcurrentHashMap's Java 8 design compared with Java 7.
* **Java 7:** 16 `Segment`s (each a ReentrantLock plus its own table). Writers to different segments run in parallel; the concurrency level is fixed.
* **Java 8+:** one table. An empty bin is filled with a **CAS**; an occupied bin is locked with `synchronized` on its head node, which re-checks that the head hasn't changed. `get` is lock-free (volatile/acquire reads).
* **Resize:** cooperative. `transfer` hands out strides to threads, completed bins become `ForwardingNode`s (hash `MOVED`), and other writers call `helpTransfer`.
* **Size:** `baseCount` plus `CounterCell[]` (striped like LongAdder, `@Contended` to avoid false sharing).
* **sizeCtl:** one volatile int that means "initialising", "resizing with N helpers", or "next threshold".
* **Treeified bins** use a `TreeBin` with its own read-write `lockState`, so readers can walk the linked `next` chain while a writer rebalances.

Why `synchronized` and not ReentrantLock? Bin locks are almost never contended. `synchronized` costs no extra object per bin and is heavily optimised by the JIT.

### 4. ConcurrentHashMap's `size()` returns 10, but another thread just inserted. Is it a bug?
No. `size()` sums the counters without a global lock. Under concurrent updates it's a best-effort snapshot, which is all you can meaningfully ask for. If you need an exact count at a moment in time, you need external coordination such as a lock or a versioned snapshot. That requirement is usually a design smell.

### 5. Why do both TreeMap and HashMap's tree bins use red-black trees rather than AVL or B-trees?
Red-black trees need at most 2 rotations per insert and 3 per delete, compared with up to O(log n) for AVL deletes. That's better for workloads with many writes. AVL trees are more tightly balanced (height ~1.44 log n versus 2 log n), so lookups are slightly faster. B-trees win on disk and in cache-line terms; that's why databases use them, and why a B-tree-like structure could beat TreeMap for read-heavy in-memory workloads.

### 6. How does `LinkedHashMap` implement LRU with no extra work in `get`?
HashMap calls `afterNodeAccess` on every access. When `accessOrder` is true, LinkedHashMap moves the entry to the tail of its doubly linked list in O(1). After each insertion, `afterNodeInsertion` calls `removeEldestEntry(head)`. Head is the LRU entry, tail the MRU. **Caveat:** in access-order mode, `get` is a **structural modification**, so iterating while calling `get` throws CME, and a `Collections.synchronizedMap` wrapper must serialise reads too.

### 7. What does `ArrayList.removeIf` do differently from removing inside a loop?
It's a single pass. It records the indexes to remove (in a bit array), then compacts the array once, which is O(n). Calling `remove(i)` in a loop is O(n²) because of repeated shifting. `removeIf` also checks for concurrent modification once at the end, and the predicate is never called on a half-shifted array.

### 8. How do `subList`, `headMap`, `keySet` and `Collections.unmodifiable*` relate? What are the production risks?
They're all **views**: O(1) to create and backed by the original.
* `subList` checks the parent's `modCount` and throws CME once the parent changes structurally.
* Views **retain** the whole backing collection. Keeping `bigList.subList(0, 10)` in a cache pins `bigList` in memory. Copy what you keep: `new ArrayList<>(list.subList(0, 10))` or `List.copyOf(...)`.
* An unmodifiable view isn't immutable. If someone still holds the backing list, they can change it while others read, which is a data race.

### 9. Why is `PriorityQueue(Collection)` O(n) but adding n elements O(n log n)?
Floyd's heapify sifts down from the last internal node. Half the nodes are leaves (no work), a quarter move at most one level, and so on. Σ h·n/2^(h+1) = O(n). Inserting one at a time runs a sift-up of up to log i for each element.

### 10. How do the `java.util.concurrent` skip lists stay lock-free when deleting?
In ConcurrentSkipListMap, deleting a node first CASes its value to null (a logical delete), then appends a **marker node** after it, and only then unlinks it. Without the marker, a concurrent insert could CAS a new node onto `deleted.next` and that insert would be lost. Index levels are random (geometric, p = ½), so there's no rebalancing, which is exactly why skip lists are attractive for lock-free sorted maps.

---

## B. Concurrency & the Java Memory Model (11–22)

### 11. A plain HashMap is built in a constructor and read by many threads. Is that safe?
It's safe **if the map is safely published and never modified afterwards**: assign it to a `final` field (final-field semantics), a `volatile` field, or hand it over through a thread-safe channel. Publishing it through a plain non-final field is a data race: readers may see a partly constructed table. The best approach is to wrap it in `Map.copyOf` and store it in a `final` field, which makes it immutable and documents the intent.

### 12. Is `Collections.synchronizedList` enough for "check-then-act"?
No. Each call is atomic, but `if (!list.contains(x)) list.add(x)` is two calls. You must hold `synchronized (list) { … }` around both. The same applies to iteration, which must also be inside a synchronized block, because the iterator itself isn't synchronized. Prefer collections whose atomic compound operations are built in: CHM `putIfAbsent`/`computeIfAbsent`, `CopyOnWriteArrayList.addIfAbsent`.

### 13. Why are null keys and values forbidden in ConcurrentHashMap but allowed in HashMap?
In a single thread, `get(k) == null` can be disambiguated with `containsKey(k)`. Concurrently, the map can change between those two calls, so null would mean either "absent" or "present with null", and you could never tell which. Banning null makes `get`, `putIfAbsent` and `computeIfAbsent` unambiguous without locking.

### 14. What are the dangers of `ConcurrentHashMap.computeIfAbsent`?
* The mapping function runs **while holding the bin lock**. A slow function (a remote call, a DB query) blocks every writer whose key hashes to that bin, and in a small table that can be a lot of keys.
* A function that **writes to the same map** can deadlock (two bins locked in opposite order) or hit a recursive update. Java 8 could spin forever (JDK-8062841); Java 9+ throws `IllegalStateException`.
* Fix: compute the value outside, then call `putIfAbsent`. Or store a `CompletableFuture` and cache the future, not the value, so the expensive call runs outside the lock and is de-duplicated (the "memoizer" pattern from *Java Concurrency in Practice*).

```java
ConcurrentHashMap<K, CompletableFuture<V>> cache = new ConcurrentHashMap<>();
V get(K key) {
    return cache.computeIfAbsent(key, k -> CompletableFuture.supplyAsync(() -> load(k), pool)).join();
}
```

### 15. CopyOnWriteArrayList vs `synchronizedList` vs `ConcurrentLinkedQueue`: how do you choose?
| Workload | Choice | Reason |
|---|---|---|
| Reads ≫ writes, small list (listeners, config) | `CopyOnWriteArrayList` | lock-free reads, snapshot iteration |
| Balanced reads/writes, needs index access | `synchronizedList`, or redesign | simple but a single lock |
| Producer/consumer FIFO | `ConcurrentLinkedQueue` (non-blocking) or a `BlockingQueue` (back-pressure) | lock-free CAS / bounded blocking |
| Concurrent sorted | `ConcurrentSkipListMap/Set` | lock-free O(log n) |

### 16. Explain false sharing and where the JDK guards against it in collections.
Two hot variables on the same 64-byte cache line, written by different cores, keep invalidating each other's caches. ConcurrentHashMap's `CounterCell` (and `LongAdder`'s `Cell`) is annotated `@jdk.internal.vm.annotation.Contended`, which pads it onto its own cache line. `Exchanger`, and the head/tail fields of some queues, use padding as well. At the application level, avoid putting per-thread counters in adjacent array slots. Use LongAdder, or pad them.

### 17. LinkedBlockingQueue vs ArrayBlockingQueue for a high-throughput pipeline?
* **LBQ:** separate `putLock` and `takeLock`, so a producer and a consumer don't contend with each other. It allocates a node per element (GC churn). Its default capacity is `Integer.MAX_VALUE`, which is effectively unbounded and therefore risky.
* **ABQ:** one lock (producers and consumers contend), but a preallocated array with no per-element garbage, and optional fairness.
* At very high rates (millions of messages per second), both lose to the LMAX Disruptor or JCTools SPSC/MPSC queues, which use lock-free ring buffers, padding and batching.
* **Always bound the queue** and decide what happens when it's full: block, drop, apply caller-runs back-pressure, or shed load.

### 18. What happens to `Collections.synchronizedMap` and `Vector` under virtual threads (Java 21)?
They use `synchronized`. In JDK 21–23, a virtual thread that blocks while inside `synchronized`, or while trying to enter a contended monitor, **pins** its carrier platform thread, so under heavy contention throughput collapses towards the carrier pool size. JDK 24 (JEP 491) removed most of this pinning. Practical advice: on Java 21, prefer `java.util.concurrent` collections (which use CAS and `ReentrantLock`) in virtual-thread-heavy code, and diagnose pinning with `-Djdk.tracePinnedThreads` / the JFR `jdk.VirtualThreadPinned` event.

### 19. Is iterating a ConcurrentHashMap while other threads write to it safe? What can you see?
Yes, it's safe. Iterators are weakly consistent: they never throw CME, never return an element twice, and reflect the state at some point during or after the iterator's creation. A key inserted during iteration may or may not appear. Values are read through volatile fields, so you see values that were really written. Don't build invariants that span keys ("sum of all values = 100") on iteration alone.

### 20. How would you implement a thread-safe bounded LRU cache?
Options, from simplest to most scalable:
1. `Collections.synchronizedMap(new LinkedHashMap<>(cap, .75f, true){ removeEldestEntry… })`. It's correct, but **every get is a write** (it reorders the list), so all access is serialised on one lock.
2. A `ReentrantLock` around a HashMap plus a doubly linked list. Same single lock, but you control it (try-lock, metrics).
3. **Striping:** N independent LRU segments chosen by hash. Concurrency improves, but eviction becomes approximate.
4. The **Caffeine-style** design: a ConcurrentHashMap for data, with reads recorded into lossy per-thread ring buffers and replayed in batches under a non-blocking try-lock to update the eviction policy (W-TinyLFU). Reads never block on the policy.

In production, use **Caffeine**: it has a near-optimal hit rate, TTL/refresh, and stats. Write your own only for learning or when you have unusual constraints.

### 21. Why can `HashMap` be unsafe even with "only one writer and many readers"?
Without happens-before ordering, readers can see a partly linked node, a stale table reference during resize, or a `size` that doesn't match the table, and the JIT may hoist reads out of loops so a reader never sees the update at all. "One writer" doesn't remove the need for publication. Use CHM, or copy-on-write publication of immutable maps through a `volatile` reference:

```java
private volatile Map<String, Route> routes = Map.of();
void reload(Map<String, Route> fresh) { routes = Map.copyOf(fresh); }   // readers: routes.get(k)
```

### 22. Explain the parallel-stream pitfalls with collections.
* The source must split well. ArrayList, arrays, `IntStream.range` and HashSet (by bins) split well. **LinkedList and `Stream.iterate`** split poorly.
* Shared mutable state (`list.add` from `forEach`) is a data race. Use `collect`, which does thread-confined accumulation and then a merge.
* `Collectors.toMap` merges maps (expensive). `groupingByConcurrent` / `toConcurrentMap` use one CHM, which helps when ordering doesn't matter.
* Everything runs on the **common ForkJoinPool**, so a blocking task starves the whole JVM. Don't put I/O in parallel streams.
* For small N (under ~10k cheap operations), the overhead usually outweighs the gain. Measure with JMH.

---

## C. Performance, memory & GC (23–32)

### 23. A service holds 50M `Long → Long` mappings in a HashMap and uses 6 GB of heap. What do you do?
Do the arithmetic. Each entry costs about 32 B (Node) + 2 × 16 B (Long) + about 8 B (table share), roughly 72 B, compared with 16 B of real data. Options:
1. **Primitive maps** (fastutil `Long2LongOpenHashMap`, Eclipse Collections, HPPC). Open addressing over `long[]` brings it to about 20 B per entry. That's 3–4× smaller and faster, with no boxing and much less GC.
2. A **sorted `long[]` plus binary search** if the data is read-only. That's 16 B per entry, the smallest and most cache-friendly option.
3. **Off-heap** (Chronicle Map, MapDB) or an external store (Redis) if it must survive restarts or be shared.
4. Keep the heap under 32 GB so **compressed oops** stay enabled, or adjust object alignment (`-XX:ObjectAlignmentInBytes`).

Measure with JOL / a heap histogram (`jcmd <pid> GC.class_histogram`) before and after.

### 24. When does LinkedList beat ArrayList in real benchmarks?
Rarely. Only with many insertions or removals at positions you **already hold an iterator to**, or at the head, on large lists. Even then, `ArrayDeque` beats LinkedList for operations at the ends. ArrayList's contiguous memory makes prefetching work, while LinkedList has a pointer chase and a cache miss per node, plus 24 B per element of overhead and GC tracing work. The usual senior answer: "I've almost never had a case where LinkedList won under JMH."

### 25. How do you size collections to avoid resize costs, and when does it matter?
* `new ArrayList<>(n)`, `HashMap.newHashMap(n)` (Java 19), and `new ArrayDeque<>(n)`.
* A HashMap resize is O(n) and allocates a new table. For a map with millions of entries, that's a latency spike plus a large allocation, which may go straight into the old generation as a humongous object under G1.
* It matters in hot loops, batch jobs that build big maps, and latency-sensitive paths. For small, short-lived collections it doesn't. Avoid premature tuning.

### 26. What are the costs of autoboxing in collections, and how do you reduce them?
Allocation (an `Integer` outside −128..127 is a new object), pointer indirection, extra GC work, and `==` bugs. Mitigations: primitive collections, `IntStream`/`mapToInt`, `int[]` buffers, and `Integer.valueOf` caching (the upper bound can be tuned with `-XX:AutoBoxCacheMax`). Escape analysis can remove some boxes in hot code, but don't rely on it.

### 27. What is hash flooding, and how do Java's collections defend against it?
An attacker sends many keys with colliding hash codes. `String` hashes are deterministic, so you can generate colliding strings from combinations of `"Aa"` and `"BB"`. These might be HTTP parameters, JSON object keys or headers. With chained bins, n colliding inserts cost O(n²) and can take a server down. Defences:
* Java 8 tree bins: colliding **Comparable** keys (such as String) degrade to O(log n) per operation instead of O(n).
* Framework limits: maximum parameter count and maximum JSON object size (Tomcat's `maxParameterCount`, Jackson's `StreamReadConstraints`).
* Don't use untrusted input as keys in unbounded maps. Validate it and cap the size.

(Java 7u6–7u40 had an "alternative hashing" option for Strings; it was removed in Java 8 in favour of tree bins.)

### 28. How do you find which collection causes a memory leak in production?
1. Confirm a leak: old-gen usage keeps rising after full GCs (GC logs, or the JFR `OldObjectSample` event).
2. Take a heap dump (`jcmd <pid> GC.heap_dump`, or `-XX:+HeapDumpOnOutOfMemoryError`).
3. In Eclipse MAT or VisualVM, open the **dominator tree** and find the biggest retained sizes, then use "path to GC roots".
4. Common culprits: a static `Map` cache with no eviction, a listener list that never gets unregistered, a `ThreadLocal` in a thread pool that's never removed, `WeakHashMap` values that reference their keys, sublists or views retaining huge parents, unbounded `LinkedBlockingQueue` backlogs, and session maps.
5. Fix: bound the structure (Caffeine `maximumSize`/TTL), apply lifecycle hooks, copy instead of keeping views, add metrics on collection sizes.

### 29. What makes iterating a HashMap slow when it has few entries, and what's the fix?
Iteration visits **every bin** (O(capacity + size)). A map that grew to 1M entries and was then cleared still has a table with 1M+ slots, because HashMap **never shrinks**. Iterating it is slow and the table keeps that memory. Fix: replace the map (`map = new HashMap<>()`), or use `LinkedHashMap`, whose iteration is O(size).

### 30. How would you benchmark ArrayList vs ArrayDeque vs LinkedList correctly?
Use **JMH**. It handles warm-up, forks, dead-code elimination (via Blackhole), and constant folding. Parameterise the size (10, 1k, 1M) because cache effects change the result. Look at allocation with `-prof gc`. Never use a `System.nanoTime()` loop in `main`. (The LinkedList timing demo in chapter 03 is only an illustration.)

### 31. What are the GC implications of very large collections?
* A huge `Object[]` (a big ArrayList, or a HashMap table) is a **humongous object** in G1 (≥ half a region). It's allocated directly in the old generation and can fragment the heap. Consider larger regions (`-XX:G1HeapRegionSize`) or chunked structures.
* Millions of small nodes increase GC marking time, which is proportional to live objects and references. Fewer, larger arrays (primitive or open-addressing maps) mark faster.
* Generational ZGC (Java 21+) handles large heaps with sub-millisecond pauses, but allocation rate still costs CPU.

### 32. `Stream.toList()` vs `Collectors.toList()` vs `Collectors.toUnmodifiableList()`?
`Stream.toList()` (Java 16) returns an unmodifiable list that **permits nulls**, with an optimised implementation for SIZED streams. `Collectors.toList()` returns an ArrayList (mutability isn't guaranteed by the spec, but it's mutable in practice). `toUnmodifiableList()` rejects nulls. Pick the one that matches your API contract, and don't rely on mutability you weren't promised.

---

## D. Low-level design scenarios (33–42)

### 33. Design an in-memory rate limiter: 100 requests per user per minute, sliding window.
```java
class SlidingWindowLimiter {
    private final int limit; private final long windowMs;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    SlidingWindowLimiter(int limit, long windowMs) { this.limit = limit; this.windowMs = windowMs; }

    boolean allow(String user) {
        long now = System.currentTimeMillis();
        Deque<Long> q = hits.computeIfAbsent(user, u -> new ArrayDeque<>());
        synchronized (q) {                                   // per-user lock, not global
            while (!q.isEmpty() && now - q.peekFirst() >= windowMs) q.pollFirst();
            if (q.size() >= limit) return false;
            q.addLast(now);
            return true;
        }
    }
}
```
**Trade-offs to discuss:** O(limit) memory per user, so use **sliding-window counters** (two fixed buckets weighted by overlap) or a **token bucket** (two numbers per user) at scale. Evict idle users (a Caffeine `expireAfterAccess` map). Across instances, use Redis (sorted set, or `INCR` with a TTL).

### 34. Design a consistent-hashing ring for sharding cache keys.
```java
TreeMap<Integer, String> ring = new TreeMap<>();
void addNode(String node) { for (int v = 0; v < 160; v++) ring.put(hash(node + "#" + v), node); } // virtual nodes
String nodeFor(String key) {
    Map.Entry<Integer, String> e = ring.ceilingEntry(hash(key));
    return (e != null ? e : ring.firstEntry()).getValue();      // wrap around
}
```
`ceilingEntry` is O(log n). Virtual nodes smooth the distribution. Use a good hash such as Murmur3, not `String.hashCode`. For concurrent membership changes, use copy-on-write publication of an immutable `TreeMap` snapshot, or a `ConcurrentSkipListMap`.

### 35. Design an order book (a matching engine's core data structure).
* `TreeMap<Long, ArrayDeque<Order>> bids` (comparator = reverse order) and `asks` (natural order). `firstEntry()` is the best price; the deque gives FIFO time priority within a price level.
* `HashMap<Long orderId, Order>` gives O(1) cancel lookups (each order points to its level, so cancellation is O(1) with an intrusive linked list, or O(k) with ArrayDeque).
* Use a single-threaded matching loop (LMAX style) fed by a lock-free queue, rather than concurrent maps. Determinism and cache locality beat locking.
* At extreme scale, use price-indexed arrays (when ticks are discrete) and primitive long IDs.

### 36. Design a "top-K trending hashtags in the last 5 minutes" component.
* Use per-minute buckets, each a `HashMap<String, Integer>`, in a ring of 5 (an ArrayDeque that rotates every minute). The total is the sum across buckets, or a running total maintained by adding the new bucket and subtracting the expired one.
* For top-K: a min-heap of size K over the aggregate is O(n log K). Or keep a `TreeMap<Integer, Set<String>>` updated incrementally.
* At huge cardinality, use a **Count-Min Sketch** plus a heap of size K (approximate, fixed memory), or the Space-Saving algorithm.
* Discuss accuracy against memory, and how often you recompute versus maintain the answer incrementally.

### 37. Design an LFU cache with O(1) operations.
```
HashMap<K, Node>                       key → (value, freq)
HashMap<Integer, LinkedHashSet<K>>     freq → keys in LRU order within that freq
int minFreq
get: bump freq (move the key from set[f] to set[f+1]; if set[f] is empty and f == minFreq, minFreq++)
put (full): evict set[minFreq].iterator().next()   → LRU among the least-frequent
```
Mention its weakness: old popular items never age out (cache pollution). W-TinyLFU (Caffeine) fixes this with a frequency sketch and periodic aging.

### 38. Design an autocomplete for 10M product names.
* For a simple in-memory version, use `TreeMap<String, …>` / `ConcurrentSkipListMap`: `subMap(prefix, prefix + Character.MAX_VALUE)` returns all completions in O(log n + k).
* A **trie** with top-K completions cached at each node answers in O(len(prefix)).
* For memory efficiency: a sorted `String[]` plus binary search for the prefix range, or an FST (Lucene).
* Real systems: Elasticsearch completion suggesters, ranking signals, typo tolerance.

### 39. Design a job scheduler that runs tasks at given times.
* `DelayQueue<ScheduledTask>` plus worker threads calling `take()`, or `ScheduledThreadPoolExecutor` (which uses a `DelayedWorkQueue` heap internally).
* For millions of timers with coarse precision: a **hierarchical timing wheel** (Kafka, Netty's `HashedWheelTimer`) gives O(1) insert and cancel.
* Cover persistence (survive restarts), idempotency, misfire handling, and distributed locking (Quartz, db-scheduler).

### 40. Design a leaderboard: update scores and get rank and top-N quickly.
* `HashMap<Player, Integer>` for the current score, plus `TreeMap<Integer, Set<Player>>` (descending) for ordering. An update removes the player from the old score set and adds them to the new one, O(log n).
* For rank lookups in O(log n), you need an **order-statistic tree** (subtree sizes, as in `MyTreeMap.rank`), because TreeMap can't count elements before a key in O(log n).
* For a distributed version, use Redis sorted sets (ZADD / ZRANK / ZREVRANGE), which are skip lists.

### 41. Design a time-based key-value store: `set(key, value, t)`, `get(key, t)` returns the value at or before t.
```java
Map<String, TreeMap<Long, String>> store = new HashMap<>();
void set(String k, String v, long t) { store.computeIfAbsent(k, x -> new TreeMap<>()).put(t, v); }
String get(String k, long t) {
    TreeMap<Long, String> m = store.get(k);
    Map.Entry<Long, String> e = m == null ? null : m.floorEntry(t);
    return e == null ? null : e.getValue();
}
```
If timestamps are appended in increasing order, an `ArrayList` plus binary search beats TreeMap on memory and speed.

### 42. Design a thread-safe event bus with subscribe, unsubscribe and publish.
* `ConcurrentHashMap<Class<?>, CopyOnWriteArrayList<Consumer<?>>>`. Publishing iterates a snapshot (no locks, and handlers can unsubscribe during dispatch). Subscribe/unsubscribe are rare, so the copy-on-write cost is fine.
* Discuss whether handlers run synchronously or asynchronously (an executor per subscriber), error isolation, back-pressure, and memory leaks from forgotten subscribers (weak references, or returning an `AutoCloseable` subscription).

---

## E. Production incidents & debugging (43–52)

### 43. A JVM pegged at 100% CPU; thread dumps show threads stuck in `HashMap.get`. What happened?
A classic **Java 7** incident: a concurrent resize created a cycle in a bucket's linked list, so `get` loops forever. On Java 8+ the same misuse (a HashMap shared across threads) shows up as lost updates, wrong sizes and, in rare cases, a `ClassCastException` between TreeNode and Node or a loop inside tree bins. **Fix:** ConcurrentHashMap, or proper confinement/publication. **Process:** take three thread dumps 5 seconds apart (`jstack`/`jcmd Thread.print`), look for the same frames in RUNNABLE threads, and add static analysis rules (SpotBugs, Error Prone) against shared mutable collections.

### 44. An intermittent `ConcurrentModificationException` in production, but the code "has no threads".
* Check for listeners or callbacks that modify the collection during iteration (re-entrancy). This is common in observer patterns.
* A `LinkedHashMap` in access-order mode being iterated while `get` is called.
* `HashMap.computeIfAbsent` whose function modifies the map (Java 9+ throws CME).
* Hidden threads you didn't write: `@Async`, a reactive scheduler, parallel streams, servlet containers.
* Fixes: iterate over a copy, use `removeIf`, snapshot with COW for listeners, or redesign so ownership is clear.

### 45. A batch job slowed from 2 minutes to 3 hours after a "small refactor".
Typical causes: `list.get(i)` in a loop on what became a `LinkedList` (O(n²)), `contains` on a List inside a loop (O(n·m), use a HashSet), a `hashCode()` that started returning a constant or a poor value (every lookup degrades), `String +=` inside a loop, or `removeAll(list)` with a large List argument (each `contains` is O(m); wrap it in a HashSet). **Diagnose** with async-profiler or JFR flame graphs; the hot method usually jumps out.

### 46. OutOfMemoryError after a traffic spike; the heap dump shows a huge `LinkedBlockingQueue`.
An unbounded executor queue (`Executors.newFixedThreadPool` uses an unbounded LBQ) accepted work faster than the pool could process it. **Fix:** a `ThreadPoolExecutor` with a **bounded** `ArrayBlockingQueue`, a rejection policy (`CallerRunsPolicy` for back-pressure, or shedding with metrics), queue-depth alerts, and timeouts. The general rule: every queue between two components needs a bound and an overflow policy.

### 47. After adding entities to a `HashSet`, `contains(entity)` returns false after saving to the database.
The JPA entity's `hashCode()` uses a **generated ID**, which is null before `persist` and set afterwards, so the hash changed while the entity was in the set. **Fixes:** use a stable business key (natural ID) in `equals`/`hashCode`, or the pattern where `equals` compares IDs (and is false when the ID is null) and `hashCode` returns a class-constant value. Never use mutable fields. The same lesson applies to any object stored in a hash collection: the fields that feed `hashCode` must not change while it's stored.

### 48. Memory grows slowly in a long-running service with a `ThreadLocal<Map<…>>` cache.
Pool threads live forever, so each one's ThreadLocalMap entry keeps the value alive. The key is weak, but the **value is strong**, and stale entries are only cleaned up opportunistically. Fix: call `remove()` in a `finally` block or a request filter, avoid ThreadLocal caches in pools, or use an explicit bounded cache. Under virtual threads, ThreadLocal caches also multiply per thread; prefer `ScopedValue` (preview in 21, finalised later) or pass context explicitly.

### 49. Two services disagree about a map's iteration order and a test is flaky.
Somebody depended on `HashMap`, `HashSet` or `Set.of`/`Map.of` iteration order. `Set.of` and `Map.of` randomise order **per JVM run** on purpose (a salt) so this bug surfaces early. Fix: use LinkedHashMap / TreeMap / a sorted list when order matters, and compare unordered collections with set equality in tests.

### 50. A `TreeMap` keyed by a custom comparator silently "loses" records.
The comparator is inconsistent with equals: it returns 0 for distinct objects (for example, comparing only by `lastName`), so `put` overwrites. Or it violates transitivity, which corrupts the tree (or throws `IllegalArgumentException: Comparison method violates its general contract` during a sort). Fix: break ties down to a unique field (`thenComparing(Person::id)`), and test comparators with property-based tests.

### 51. GC pauses spike every few minutes in a cache-heavy service.
A large HashMap resizing (allocating a big new table), many entries promoted to old gen and then evicted (middle-age objects), or a weak/soft-reference cache being cleared all at once. Remedies: pre-size the map, use Caffeine (bounded, with amortised eviction), avoid `SoftReference` caches (their clearing is unpredictable and GC-driven), and consider off-heap storage for very large caches. Validate with GC logs (`-Xlog:gc*`) and JFR allocation profiling.

### 52. A REST endpoint returns a `List` from a shared cache and a client "mysteriously" corrupts it.
The service returned its **internal mutable list**, and a caller modified it. Fix: return `List.copyOf(...)` or an unmodifiable view, store immutable values in caches, and copy defensively at boundaries. Records with collection components need a compact constructor that does `this.items = List.copyOf(items)`.

---

## F. API design, code review & modern Java (53–62)

### 53. What collection types should a public API accept and return?
* **Accept** the most general interface you need (`Collection<? extends T>`, `Iterable<T>`, `List<T>` only when you need order or indexing), following PECS for generics.
* **Return** the most specific useful interface (`List`, `Set`, `Map`, `SequencedMap`), never `ArrayList`, so you can change the implementation later.
* **Return an empty collection, never null** (`List.of()`). Document mutability: "returns an unmodifiable snapshot".
* Don't use `Optional<List<T>>`; an empty list already means "none".

### 54. Review this code:
```java
public class Order {
    private List<Item> items;
    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }
}
```
Problems: it exposes internal mutable state (aliasing works in both directions), it isn't thread-safe, it allows null, and nothing preserves invariants (such as a total that depends on the items).
Better:
```java
public record Order(List<Item> items) {
    public Order { items = List.copyOf(items); }        // defensive, immutable, rejects nulls
    public Order add(Item i) { var l = new ArrayList<>(items); l.add(i); return new Order(l); }
}
```

### 55. How do Java 21 Sequenced Collections change API design?
You can now accept or return `SequencedCollection` / `SequencedMap` to express "ordered, with first/last access" without committing to List or LinkedHashMap. `reversed()` gives O(1) reverse views. Watch for **behavioural edge cases**: `addFirst` on `LinkedHashSet` *moves* an existing element; `SortedSet.addFirst` throws `UnsupportedOperationException`; `List.reversed()` is a view (writes go through). A migration risk is that a custom class implementing both `List` and `Deque` may now hit method-conflict compile errors on new default methods.

### 56. When would you choose Guava or Eclipse Collections over the JDK?
* **Guava:** `ImmutableList/Map` (stronger semantics, builders, deterministic ordering), `Multimap`, `Multiset`, `BiMap`, `Table`, `RangeMap`/`RangeSet`, `Interners`, `MinMaxPriorityQueue`. Mostly ergonomic, and widely understood.
* **Eclipse Collections / fastutil / HPPC:** primitive collections, rich APIs, big memory savings.
* **JCTools:** specialised lock-free queues (SPSC/MPSC) for high-throughput systems.
* Argue for a dependency with measurements (memory, latency) or a significant simplification. Avoid adding one for convenience alone in a widely shared library.

### 57. How do you make a domain value type safe to use as a key?
Make it a `record` (or a final class) with immutable fields. Base `equals`/`hashCode` on the same fields, make `compareTo` consistent with equals if it's Comparable, and defensively copy collection components. Avoid floating-point fields in keys (NaN and −0.0 make equality surprising). Document the intended identity.

### 58. Generics: explain PECS with a real API example.
`Collections.copy(List<? super T> dest, List<? extends T> src)`: the source **produces** T (`extends`), the destination **consumes** T (`super`). Likewise `Collections.max(Collection<? extends T>, Comparator<? super T>)`. Also be ready to discuss type erasure: you can't write `new T[]` (hence `Object[]` in ArrayList), raw types defeat compile-time checks (heap pollution; `Collections.checkedList` helps find it), and `List<Object>` is not a supertype of `List<String>`.

### 59. What changed in collections across Java 8 → 21 that you actually used?
* **8:** `forEach`, `removeIf`, `replaceAll`, `compute*`/`merge`, `getOrDefault`, Streams, Spliterator, tree bins in HashMap, the new CHM.
* **9:** `List/Set/Map.of`, `Map.ofEntries`, `Collectors.filtering/flatMapping`, recursive-update detection in CHM.
* **10:** `List/Set/Map.copyOf`, `toUnmodifiable*` collectors.
* **11:** `Collection.toArray(IntFunction)`.
* **12:** `Collectors.teeing`.
* **16:** `Stream.toList()`, `Stream.mapMulti`.
* **19:** `HashMap.newHashMap(n)`, `HashSet.newHashSet(n)`.
* **21:** Sequenced Collections, plus virtual threads (re-evaluate synchronized collections).

### 60. How would you migrate a legacy codebase full of `Vector`, `Hashtable` and `Enumeration`?
Inventory first: are they really shared across threads? Thread-confined ones become ArrayList/HashMap. Shared ones become CHM/COW/BlockingQueue, with the compound operations reviewed (`containsKey` + `put` → `putIfAbsent`). Keep public signatures stable with adapters (`Collections.enumeration`, `Collections.list`). Add characterisation tests before the change, and watch for null handling differences (Hashtable rejects nulls; HashMap and CHM differ from each other).

### 61. Explain `equals`/`hashCode`/`compareTo` consistency to a junior who broke production.
"Hash collections find your object by `hashCode`, then confirm it with `equals`. Sorted collections find it with `compareTo` alone. If those three disagree, or change while the object is stored, the collection can't find what you put in. Rules: equal objects need equal hashes; compareTo should be 0 exactly when equals is true; and the fields used must be immutable while the object is a key." Then add a unit-test helper (EqualsVerifier) to the build.

### 62. How do you decide between a collection and a database or cache?
Look at data size against heap, durability needs, sharing across instances, query patterns (range or secondary indexes), update rate, and consistency requirements. In-memory collections are perfect for per-instance, rebuildable, bounded data. Once you need persistence, sharing or eviction policies, use a cache library (Caffeine), a distributed cache (Redis/Hazelcast), or a database. Don't grow a hand-rolled one.

---

## G. Rapid-fire round

| Question | Short answer |
|---|---|
| HashMap treeify threshold / min capacity | 8 / 64 (back to a list at 6) |
| HashMap default capacity / load factor / first threshold | 16 / 0.75 / 12 |
| Hashtable default capacity / growth | 11 / 2n + 1 |
| ArrayList growth / ArrayDeque growth / Vector growth | 1.5× / 2× while small then 1.5× / 2× |
| PriorityQueue default capacity | 11 |
| CHM: lock type for occupied bins | `synchronized` on the bin's head node |
| CHM: how is an empty bin filled | CAS |
| CHM: sentinel hash of ForwardingNode | `MOVED = -1` |
| What makes `Set.of` order differ between runs | a random SALT chosen at JVM start |
| Why `ArrayList.elementData` is transient | custom serialization writes only `size` elements |
| `IdentityHashMap` collision strategy | linear probing in one interleaved key/value array |
| `WeakHashMap` cleanup mechanism | `ReferenceQueue` + `expungeStaleEntries()` |
| Stable sorts in the JDK | `List.sort` / `Collections.sort` / `Arrays.sort(Object[])` (TimSort) |
| Unstable sort | `Arrays.sort(primitive[])` (dual-pivot quicksort) |
| Max elements of an ArrayList | about `Integer.MAX_VALUE - 8` (VM array limit) |
| Fastest way to clear and reuse a huge HashMap | replace it with a new map (clear() keeps the large table) |
| Concurrent sorted map | `ConcurrentSkipListMap` |
| Queue used by `newCachedThreadPool` | `SynchronousQueue` |
| Queue used by `newFixedThreadPool` | unbounded `LinkedBlockingQueue` |
| Structure behind `ScheduledThreadPoolExecutor` | `DelayedWorkQueue` (binary heap) |
| Node count at which a bucket is actually treeified | the **9th** node (binCount ≥ 7), table ≥ 64 |
| TreeNode extends… | `LinkedHashMap.Entry` (so ~56 B vs 32 B for Node) |
| CHM tree-bin wrapper / its hash | `TreeBin` / `TREEBIN = -2` |
| Stream Gatherers final in | JDK 24 (JEP 485) |
| `List.ofLazy` / `Map.ofLazy` / `Set.ofLazy` | JDK 26 / 26 / 27, preview (JEP 526, 531) |
| Compact object headers default | JDK 27 (product since JDK 25, JEP 519) |
| `synchronized` stops pinning virtual threads | JDK 24 (JEP 491) |

---

## H. Treeification & Java 21–27 features (63–74)

### 63. Exactly when does a HashMap bucket become a tree? Most candidates say "at 8". What's the precise answer?
In `putVal`, after appending a node, the check is `binCount >= TREEIFY_THRESHOLD - 1`, where `binCount` is the index of the old tail. The bucket then holds `binCount + 2` nodes, so treeification triggers **when the 9th node is added** to an 8-node list. Even then, `treeifyBin` first checks `table.length < MIN_TREEIFY_CAPACITY (64)`; if the table is smaller, it **resizes instead**. With a constant `hashCode()` starting from the default 16 buckets, you see two useless resizes (16→32→64) before the bucket is finally treeified at the 11th node. See the trace in [chapter 20](20-Treeification-Deep-Dive.md).

### 64. Your keys don't implement Comparable. Does treeification still help against collisions?
Only partly. Tree order is hash → `compareTo` (only when both keys are the *same* class implementing `Comparable<ThatClass>`) → `tieBreakOrder` (class name, `identityHashCode`). For identical hashes and non-comparable keys, `find()` can't choose a direction, so it searches the right subtree recursively and then continues left, which tends towards O(n). The robust fix is a good `hashCode()`; making keys `Comparable` (records with a natural order, for example) is the second line of defence. Watch out for `implements Comparable<Object>`: `comparableClassFor` rejects it.

### 65. How does untreeify work, and why is the threshold 6 rather than 8?
There are two paths. (1) During a resize, `TreeNode.split` divides a tree into lo/hi halves by `hash & oldCap`; a half with ≤ 6 nodes becomes a list, and if one half is empty the tree moves over intact. (2) In `removeTreeNode`, a structural check (`root.right == null || root.left == null || root.left.left == null`) detects a tree that has become "too small", which is roughly 2–6 nodes. The gap between 6 and 8 is **hysteresis**: it stops a bucket flip-flopping between list and tree at the boundary.

### 66. Why does `HashMap.TreeNode` extend `LinkedHashMap.Entry`, and what does that cost?
So a single node type can serve both maps. LinkedHashMap needs `before`/`after` on every entry, including entries in tree bins. In a plain HashMap those two fields are wasted, making a TreeNode about 56 bytes versus 32 for a Node. That's acceptable because tree bins are statistically rare (P(8 in a bucket) ≈ 6·10⁻⁸ with a good hash). When nodes are swapped between list and tree, LinkedHashMap's `transferLinks` copies the `before`/`after` pointers, so its iteration order survives.

### 67. How does ConcurrentHashMap let `get()` read a tree bin while a writer rebalances it?
The slot holds a `TreeBin` with an `int lockState`: WRITER = 1, WAITER = 2, and READER = +4 for each reader. A reader that sees WRITER or WAITER walks the bucket's **linked list** (`first → next`), which is O(n) but never blocks. Otherwise it CASes the READER count up, searches the tree in O(log n), and decrements. A writer, already holding `synchronized(TreeBin)`, takes WRITER with a CAS. If readers are present it sets WAITER, so new readers switch to the list, and then waits (parks) until the readers drain. `src/custom/MyConcurrentHashMap.java` implements this and tests it under concurrent resizes.

### 68. Walk through ConcurrentHashMap's cooperative resize.
A resize is triggered when the count exceeds `sizeCtl` (0.75n), or by `treeifyBin` on a small table. The first thread allocates `nextTable` and sets `transferIndex = n`. Any thread, whether the starter or a writer that hits a `ForwardingNode` and calls `helpTransfer`, CASes `transferIndex` down by a **stride** (at least 16 bins) and moves those bins from high to low. For each bin: lock the head, split it into lo/hi (lists, or TreeBins that untreeify at ≤ 6), write both halves into `nextTable`, then put a `ForwardingNode` (hash MOVED) in the old slot. Readers that hit a ForwardingNode follow it into `nextTable`. The last helper to finish publishes `table = nextTable`. In the JDK, the helper count and the resize stamp are packed into `sizeCtl`.

### 69. What did JDK 21's Sequenced Collections change internally, and what can break when you upgrade?
New interfaces (`SequencedCollection`, `SequencedSet`, `SequencedMap`) with default methods were retrofitted onto existing types. Internally: `ArrayList.reversed()` and `LinkedHashMap.reversed()` are **views** with index or link mapping, and `LinkedHashMap.putFirst/putLast` use an internal put mode so `newNode` links at the head or tail. Risks when upgrading: (1) custom classes implementing both `List` and `Deque` get conflicting inherited defaults (for example `reversed()` with different return types) and stop compiling; (2) Kotlin and other JVM languages had their own `getFirst`/`removeFirst` extension functions, which now clash with the JDK methods; (3) `LinkedHashSet.addFirst` *moves* an existing element, which surprises code that expected "add if absent".

### 70. Gatherers vs Collectors vs custom Spliterators: when would you write a Gatherer?
Use a **Collector** for terminal reductions. Use a **Gatherer** (JDK 24, JEP 485) for an *intermediate* operation that needs state, emits a different number of elements than it receives (one-to-many or many-to-one), or must stop early: windows, deduplication by key, running aggregates, rate-limited or concurrent mapping. It plugs into the existing pipeline and stays lazy. The integrator returns `false` to short-circuit, `push` reports downstream rejection, and a `combiner` enables parallel execution. Before gatherers you had to drop down to a custom `Spliterator` (verbose, and it breaks the fluent pipeline) or collect into a list and re-stream it (not lazy, and no infinite streams). `Gatherers.mapConcurrent` is the idiomatic way to fan out I/O on **virtual threads** with bounded concurrency while keeping the input order. See [`MyGatherers.java`](../src/main/java/com/javaprep/collections/custom/MyGatherers.java).

### 71. Lazy collections (`List.ofLazy`, `Map.ofLazy`, `Set.ofLazy`): what problem do they solve over a ConcurrentHashMap cache or double-checked locking?
They provide **at-most-once, thread-safe, deferred** initialisation of a fixed set of slots, with **constant-folding** by the JIT once a slot is set (the backing storage is `@Stable`), which a hand-written cache or double-checked locking can't get. They're unmodifiable, the key or index set is fixed at creation, `containsKey` doesn't trigger computation, and computed nulls are rejected (JDK 26+). Typical uses: per-tenant controllers, pools of expensive objects, feature-flag sets (`Set.ofLazy`, JDK 27). They're still a **preview** feature (JDK 25–27) and may change before finalisation. Don't use them where the key set is dynamic: that's still a job for Caffeine or CHM `computeIfAbsent`.

### 72. Compact object headers are on by default in JDK 27. What does that mean for collection-heavy services?
The header goes from 12 to 8 bytes. `HashMap.Node` drops from 32 to 24 bytes and `TreeMap.Entry`/`LinkedHashMap.Entry` from 40 to 32 (some objects don't shrink because of 8-byte alignment, e.g. `Integer` stays at 16). A map with tens of millions of entries can save hundreds of MB and reduce GC marking work, with no code change. On JDK 25/26 it's opt-in via `-XX:+UseCompactObjectHeaders`. Verify with JOL and a heap histogram before and after, and check any agents or libraries that read object headers directly.

### 73. Virtual threads: did JDK 24 make `Collections.synchronizedMap` and `Vector` safe to use again?
JEP 491 (JDK 24) removed **pinning** for `synchronized`, so a virtual thread blocked on a monitor now unmounts like it does with `ReentrantLock`. That fixes the *scalability* problem, not the *design* problem: a single global lock still serialises all access, and compound operations still need external locking. For hot shared state, `java.util.concurrent` collections remain the right choice. On JDK 21–23 the pinning issue is real; diagnose it with the JFR `jdk.VirtualThreadPinned` event.

### 74. Implement treeification in a custom HashMap in an interview: what do you say and write in 30 minutes?
1. Name the thresholds (8 / 6 / 64) and the reasons for them (Poisson, hysteresis, resize first).
2. Represent a bucket as `Node | TreeBin`, and use the same `getNode`/`putVal` dispatch on the slot's type.
3. Tree order: hash → compareTo (same class) → tie-break. Lookup: try equals first, and search both sides when compareTo can't decide.
4. Treeify when the 9th node is appended and capacity ≥ 64; otherwise resize.
5. Resize: split the tree by `hash & oldCap`, untreeify halves with ≤ 6 nodes.
6. Remove: untreeify when small.
7. Prove it: run a differential test against `java.util.HashMap` with a key class whose `hashCode()` is constant, and check the red-black invariants.

[`CustomHashMap.java`](../src/main/java/com/javaprep/collections/custom/CustomHashMap.java) is exactly that, about 800 lines including the demo and tests.

---

### How to prepare for a senior collections interview
1. Read the JDK source for `HashMap`, `ConcurrentHashMap`, `ArrayList` and `LinkedHashMap`; the comments are excellent.
2. Re-implement them yourself (chapter 17), and test them against the JDK.
3. Prepare **two or three real production stories** about collection misuse, covering detection, root cause, fix and prevention.
4. Practise the LLD scenarios out loud, and say the trade-offs each time: memory, contention, ordering, consistency, failure modes.
5. Benchmark one claim with JMH so you can say "I measured it."

➡️ Back to [README](../README.md)

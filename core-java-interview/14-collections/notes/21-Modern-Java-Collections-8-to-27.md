# 21 — Modern Java Collections, Version by Version (Java 8 → 27): Features, Internals & Custom Implementations

Each row says **what changed**, **how it works inside**, and **which file in `src/custom/` re-implements it** (all tested against the real JDK classes where the JDK feature exists in Java 21).

> Latest GA release when this was written: **JDK 27** (September 2026). Latest LTS: **JDK 25**. Features from JDK 22–27 that need a newer JDK are re-implemented here so they run on **Java 21**, with the real API shown next to them.

```mermaid
timeline
    title Collections & related platform changes
    Java 8  : Tree bins in HashMap (JEP 180) : New ConcurrentHashMap : Streams, Spliterator : compute/merge/removeIf
    Java 9  : List/Set/Map.of (JEP 269) : CHM recursive-update detection
    Java 10 : copyOf : toUnmodifiable* collectors
    Java 11 : toArray(IntFunction)
    Java 12 : Collectors.teeing
    Java 16 : Stream.toList
    Java 19 : HashMap.newHashMap & friends
    Java 21 : Sequenced Collections (JEP 431) : Virtual threads (JEP 444)
    Java 22-23 : Stream Gatherers previews (JEP 461, 473)
    Java 24 : Gatherers final (JEP 485) : synchronized no longer pins virtual threads (JEP 491) : Compact object headers experimental (JEP 450)
    Java 25 : StableValue preview (JEP 502) : Compact object headers product (JEP 519)
    Java 26 : LazyConstant, List.ofLazy, Map.ofLazy (JEP 526)
    Java 27 : Set.ofLazy (JEP 531) : compact headers on by default
```

---

## Java 8: the biggest internal rewrite

| Feature | Internals | Custom implementation |
|---|---|---|
| **HashMap tree bins** (JEP 180) | a bucket with more than 8 nodes becomes a red-black tree if table ≥ 64; back to a list at ≤ 6 | [`CustomHashMap.java`](../src/main/java/com/javaprep/collections/custom/CustomHashMap.java) and chapter [20](20-Treeification-Deep-Dive.md) |
| **HashMap tail insertion + lo/hi split** | no more Java 7 resize cycles; the split is decided by one bit `hash & oldCap` | `CustomHashMap.resize()` |
| **New ConcurrentHashMap** | Segments removed; CAS on empty bins, `synchronized` on the bin head, `TreeBin` with a read/write `lockState`, cooperative resize with `ForwardingNode`, `CounterCell` sizing | [`MyConcurrentHashMap.java`](../src/main/java/com/javaprep/collections/custom/MyConcurrentHashMap.java) (`Java8Map`) |
| **Default methods on Map** | `getOrDefault`, `putIfAbsent`, `remove(k,v)`, `replace`, `replaceAll`, `forEach`, `computeIfAbsent`, `computeIfPresent`, `compute`, `merge`. HashMap overrides all of them to do **one** bucket lookup instead of two | `CustomHashMap` |
| **`Collection.removeIf`** | ArrayList: a single pass. It marks matches in a `long[]` bitmap, then compacts once, O(n) | [`MyArrayList.java`](../src/main/java/com/javaprep/collections/custom/MyArrayList.java) |
| **`List.sort`, `replaceAll`, `forEach`** | ArrayList sorts its own array in place (TimSort). `sort` and `replaceAll` increment `modCount`, so open iterators fail | `MyArrayList` |
| **Streams + Spliterator** | `ArrayList.spliterator()` splits index ranges in half, and HashMap's splits bucket ranges. Lazy pipeline, fused into a single pass | chapter 14, `MyGatherers` driver |

```java
// Java 8 compute family: one lookup, atomic per key in CHM
counts.merge(word, 1, Integer::sum);
index.computeIfAbsent(letter, k -> new ArrayList<>()).add(word);
```

---

## Java 9: immutable collection factories (JEP 269)

```java
List<String> l = List.of("a", "b", "c");
Set<Integer> s = Set.of(1, 2, 3);
Map<String, Integer> m = Map.of("x", 1, "y", 2);
Map<String, Integer> big = Map.ofEntries(Map.entry("k1", 1), Map.entry("k2", 2));
```

### Internals (`java.util.ImmutableCollections`)
| Factory | Class | Layout |
|---|---|---|
| `List.of(a)`, `List.of(a,b)` | `List12` | two fields `e0`, `e1` (no array; `e1 = EMPTY` sentinel for size 1) |
| `List.of(…)` with 0 or ≥ 3 elements | `ListN` | a trusted `Object[]` |
| `Set.of(a)`, `Set.of(a,b)` | `Set12` | two fields |
| `Set.of(…)` with ≥ 3 elements | `SetN` | **open addressing**: table length = 2 × size, **linear probing** |
| `Map.of(k,v)` | `Map1` | two fields |
| `Map.of(…)` with ≥ 2 entries | `MapN` | keys and values **interleaved** in one `Object[]` (`[k0,v0,k1,v1,…]`), probing on the even slots |

* **No nulls anywhere**, not even `contains(null)`, which throws NPE.
* Duplicate elements or keys → `IllegalArgumentException` **at creation** (detected while probing).
* **Randomised iteration:** a per-JVM `SALT` chooses the start slot *and* the direction for `SetN`/`MapN`, so iteration order changes between runs on purpose. Code that depends on it breaks early, in tests, rather than after a JDK upgrade.
* Memory: `List.of(a, b)` is a single small object, against an ArrayList plus a 10-slot array.

Custom implementation: [`MyImmutableCollections.java`](../src/main/java/com/javaprep/collections/custom/MyImmutableCollections.java). Its output shows the same set iterated with two different SALTs:
```
SetN table (length 2×4 = 8, linear probing): _ cherry apple _ _ banana date _
iteration with SALT=…  → [cherry, apple, banana, date]
iteration with another JVM's SALT → [apple, cherry, date, banana]   ← same set, different order
```

**Also in Java 9:** `ConcurrentHashMap.computeIfAbsent` and `compute` detect a mapping function that modifies the same map and throw `IllegalStateException("Recursive update")`. In Java 8 the same code could hang. `HashMap` throws `ConcurrentModificationException` in the same situation (implemented in `CustomHashMap.computeIfAbsent`).

---

## Java 10–16: smaller additions

| Version | Feature | Internals / notes |
|---|---|---|
| 10 | `List.copyOf`, `Set.copyOf`, `Map.copyOf` | **zero-copy** when the argument is already an immutable collection (`listCopyOf(many) == many` in the custom file) |
| 10 | `Collectors.toUnmodifiableList/Set/Map` | collects into a normal list, then wraps it with the trusted-array factory |
| 11 | `Collection.toArray(IntFunction<T[]>)` | `list.toArray(String[]::new)`. The generator is called with size 0; the default implementation then calls `toArray(T[])` |
| 12 | `Collectors.teeing(c1, c2, merger)` | feeds every element to two collectors and merges both results |
| 16 | `Stream.toList()` | an unmodifiable `ListN` that **allows nulls** (`listFromTrustedArrayNullsAllowed`), unlike `List.of` and `toUnmodifiableList`, which reject them |

---

## Java 19: pre-sized hash collections

```java
Map<String, User> users = HashMap.newHashMap(1_000);         // also: HashSet.newHashSet, LinkedHashMap.newLinkedHashMap,
                                                             //       LinkedHashSet.newLinkedHashSet, WeakHashMap.newWeakHashMap
```
`new HashMap<>(1000)` is a classic mistake: 1000 is the *capacity*, so the map resizes at 750 entries. `newHashMap(n)` computes `ceil(n / 0.75)` first, so n entries fit without any resize. For example, `newHashMap(100)` gives a 256-bucket table (`CustomHashMap.newHashMap`).

---

## Java 21: Sequenced Collections (JEP 431) and virtual threads

### New interfaces
```
SequencedCollection<E>  : addFirst, addLast, getFirst, getLast, removeFirst, removeLast, reversed()
SequencedSet<E>         : reversed() returns SequencedSet
SequencedMap<K,V>       : firstEntry, lastEntry, pollFirstEntry, pollLastEntry, putFirst, putLast,
                          reversed(), sequencedKeySet(), sequencedValues(), sequencedEntrySet()
```
They're retrofitted onto List, Deque, LinkedHashSet, SortedSet, LinkedHashMap and SortedMap.

### Internals worth knowing
| Class | How it implements the new methods |
|---|---|
| `ArrayList` | `addFirst` = `add(0, e)` (O(n)); `getLast` = `get(size-1)`; `reversed()` returns a **view** (`ReverseOrderListView`) that maps index `i` to `size-1-i`, so writes go through |
| `LinkedHashMap` | `putFirst`/`putLast` set an internal *put mode* so that the new node is linked at the head or tail (or an existing node is **moved** there); `reversed()` is a view walking `tail → before` |
| `LinkedHashSet` | `addFirst(e)` **moves** an existing element to the front |
| `TreeSet`/`TreeMap` | `getFirst` = `first()`; `addFirst`/`putFirst` throw `UnsupportedOperationException` (the order is defined by the comparator) |
| `Deque` | already had all the methods; `reversed()` is a view using `descendingIterator` |

Custom implementations: `MyArrayList` (sequenced methods plus a `reversed()` view, tested against `ArrayList`) and [`MyLinkedHashMap.java`](../src/main/java/com/javaprep/collections/custom/MyLinkedHashMap.java) (`putFirst`, `putLast`, `pollFirstEntry`, `firstEntry`/`lastEntry`, reversed order, tested against `java.util.LinkedHashMap` over 150,000 operations in both insertion and access order).

### Virtual threads (JEP 444) and collections
* Under heavy load with virtual threads, a `synchronized` block that blocks **pins** the carrier thread in JDK 21–23. This matters for `Vector`, `Hashtable`, the `Collections.synchronized*` wrappers, and CHM's per-bin `synchronized`, although the CHM bin locks are held only very briefly.
* `java.util.concurrent` queues and locks (`ReentrantLock`, `Condition`) unmount the virtual thread instead of pinning.

---

## Java 22–24: Stream Gatherers (JEP 461 → 473 → **final in 24 via JEP 485**)

A **Gatherer is a custom intermediate operation**, just as a Collector is a custom terminal operation.

```java
// Real JDK 24+ API
Stream.of(1,2,3,4,5).gather(Gatherers.windowFixed(2)).toList();          // [[1, 2], [3, 4], [5]]
Stream.of(1,2,3,4).gather(Gatherers.windowSliding(3)).toList();          // [[1, 2, 3], [2, 3, 4]]
Stream.of(1,2,3).gather(Gatherers.scan(() -> 0, Integer::sum)).toList(); // [1, 3, 6]
Stream.of(1,2,3).gather(Gatherers.fold(() -> 0, Integer::sum)).toList(); // [6]
urls.stream().gather(Gatherers.mapConcurrent(16, this::fetch)).toList(); // ≤16 virtual threads, order kept

// Writing your own
static <T, K> Gatherer<T, ?, T> distinctBy(Function<? super T, ? extends K> key) {
    return Gatherer.ofSequential(
        HashSet<K>::new,                                         // initializer: private state
        Gatherer.Integrator.ofGreedy((seen, e, down) ->          // integrator: per element
            !seen.add(key.apply(e)) || down.push(e)));
}
```

### The four functions
```mermaid
flowchart LR
    I["initializer()<br/>create state"] --> G["integrator(state, element, downstream)<br/>push 0..n results;<br/>return false = stop (short-circuit)"]
    G --> G
    G --> F["finisher(state, downstream)<br/>flush leftovers at end"]
    C["combiner(s1, s2)<br/>(parallel only)"] -.-> G
```

### How it's evaluated
The pipeline pulls **one upstream element at a time**, calls the integrator, and passes whatever it pushed downstream. So gatherers work on **infinite streams** and respect **short-circuiting**: if the integrator returns `false`, or `downstream.push` returns `false` because a later stage such as `limit` is satisfied, upstream stops being pulled. Gatherers compose with `andThen`. `mapConcurrent` runs the function on virtual threads with at most N in flight and emits results **in input order**.

Custom implementation: [`MyGatherers.java`](../src/main/java/com/javaprep/collections/custom/MyGatherers.java). It includes the Gatherer interface, a lazy driver written as a Spliterator, `windowFixed`, `windowSliding`, `fold`, `scan`, `mapConcurrent` (virtual threads, Java 21), plus `distinctBy`, `takeWhileInclusive` and `dedupeConsecutive`. From its output:
```
takeWhileInclusive(<4)  [1, 2, 3, 4]   on an INFINITE stream; upstream elements pulled = 4 (short-circuit ✔)
mapConcurrent(10) 20×100ms tasks → ~220 ms (sequential would be ~2000 ms), order kept ✔
```

### Also in JDK 24
* **JEP 491:** virtual threads no longer pin their carrier inside `synchronized`, so the virtual-thread concerns about synchronized collections are largely resolved on JDK 24+.
* **JEP 450:** Compact Object Headers, experimental (see Java 25/27 below).

---

## Java 25 (LTS), 26 and 27: lazy constants and lazy collections

| JDK | JEP | API |
|---|---|---|
| 25 | 502 (preview) | `StableValue`, `StableValue.list(...)`, `StableValue.map(...)` |
| 26 | 526 (2nd preview) | renamed **`LazyConstant`**; lazy collections moved to **`List.ofLazy(size, IntFunction)`** and **`Map.ofLazy(keys, Function)`**; computed **null not allowed** |
| 27 | 531 (3rd preview) | adds **`Set.ofLazy(candidates, Predicate)`**; removes `LazyConstant.isInitialized()` and `orElse()` |

```java
// JDK 27, --enable-preview
static final LazyConstant<Config> CONFIG = LazyConstant.of(Config::load);
static final List<Worker> WORKERS = List.ofLazy(8, i -> new Worker("worker-" + i));
static final Map<String, Controller> CTRL = Map.ofLazy(Set.of("orders", "billing"), Controller::new);
static final Set<String> ENABLED = Set.ofLazy(Set.of("alice", "bob", "charlie"), n -> n.length() > 3);
```

### Why it matters for collections
* **Startup:** nothing is computed when the collection is created. Each element is computed **at most once**, on first access, even when many threads race for it.
* **Performance:** the backing storage is marked `@Stable` inside the JDK, so once an element is set, the JIT can **constant-fold** it like a `static final`. The old double-checked locking idioms can't get that.
* The collections are **unmodifiable**, and `containsKey` / `contains` on a non-candidate never trigger a computation.

### Internals reproduced in [`MyLazyCollections.java`](../src/main/java/com/javaprep/collections/custom/MyLazyCollections.java)
```
get(i):
   v = slots[i]                       ← fast path: ONE volatile read
   if v != null return v
   synchronized(lock[i]):             ← slow path, per-slot lock
       re-check; detect re-entrant init (IllegalStateException)
       v = requireNonNull(fn.apply(i)) ← JDK 26+: null results rejected
       slots[i] = v                   ← volatile publish
```
Its output confirms that 16 threads × 1,000 indexes give exactly **1,000 computations**, and every thread sees the same instance for each index.

---

## Java 24 → 27: compact object headers and collection memory

* **JEP 450** (JDK 24, experimental) → **JEP 519** (JDK 25, product feature, opt-in with `-XX:+UseCompactObjectHeaders`) → **on by default in JDK 27**.
* The object header shrinks from 12 bytes (with compressed class pointers) to **8 bytes**. Collections are mostly small objects, so they gain the most:

| Object | Standard headers | Compact headers | Saving |
|---|---|---|---|
| `HashMap.Node` (hash, key, value, next) | 32 B | 24 B | 25% |
| `LinkedList.Node` | 24 B | 24 B (8 + 3×4 = 20 → rounded up to 24) | — |
| `Integer` | 16 B | 16 B (8 + 4 = 12 → 16) | — |
| `TreeMap.Entry` | 40 B | 32 B | 20% |
| `LinkedHashMap.Entry` | 40 B | 32 B | 20% |
| `ArrayList` object itself | 24 B | 24 B (8 + 12 = 20 → 24) | — |

(Approximate: 64-bit JVM, compressed oops, 8-byte alignment. Measure your own objects with JOL.) A HashMap-heavy service can shrink its heap noticeably on JDK 25+ just by turning on compact headers, or on JDK 27 by upgrading, with no code change.

---

## What's next: Project Valhalla

**JEP 401: Value Objects (Preview)** is targeted at **JDK 28** (GA March 2027). Value classes give up identity (no `==` identity, no synchronization on them), which lets the JVM **flatten** them into fields and arrays. For collections, this points towards much denser data, such as a `Point[]` holding coordinates inline. Generic collections like `ArrayList<Point>` still store references until generics are specialised in later Valhalla work, so primitive and specialised collection libraries remain relevant for now.

---

## Summary: feature → internal idea → where to see it run

| Feature | Core internal idea | Runs in |
|---|---|---|
| Treeification (8) | Poisson-rare threshold, resize-first below 64, hash→compareTo→tieBreak order, untreeify at ≤ 6 | `CustomHashMap` |
| LinkedHashMap / LRU (1.4, sequenced in 21) | 4 hooks on HashMap + doubly linked list, `removeEldestEntry` | `MyLinkedHashMap` |
| ArrayList modern internals (8–21) | two empty arrays, overflow-safe growth, bitmap `removeIf`, reversed view | `MyArrayList` |
| ArrayDeque rewrite (9) | any capacity, `inc`/`dec` wrap, one spare slot, +2/double then +50% growth | `MyArrayDequeModern` |
| Immutable collections (9/10/16) | field-based small lists, open-addressing sets/maps, SALT-randomised order, zero-copy `copyOf` | `MyImmutableCollections` |
| ConcurrentHashMap (8) | CAS + bin locks, ForwardingNode cooperative resize, TreeBin read/write state, LongAdder size | `MyConcurrentHashMap` |
| Gatherers (24) | stateful pull-based intermediate op, short-circuit protocol, virtual-thread `mapConcurrent` | `MyGatherers` |
| Lazy collections (25–27) | per-slot at-most-once init, volatile publication, null rejection | `MyLazyCollections` |

**Sources:** OpenJDK JEP pages: [180](https://openjdk.org/jeps/180), [269](https://openjdk.org/jeps/269), [431](https://openjdk.org/jeps/431), [444](https://openjdk.org/jeps/444), [485](https://openjdk.org/jeps/485), [491](https://openjdk.org/jeps/491), [450](https://openjdk.org/jeps/450), [519](https://openjdk.org/jeps/519), [502](https://openjdk.org/jeps/502), [526](https://openjdk.org/jeps/526), [531](https://openjdk.org/jeps/531), [401](https://openjdk.org/jeps/401); JDK 26 and 27 release notes.

➡️ Back to [README](../README.md)

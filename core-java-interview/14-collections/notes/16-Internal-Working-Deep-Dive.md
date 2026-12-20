# 16 — Internal Working Deep Dive (JDK Source Level)

This chapter goes one level below chapters 02–12, down to the actual fields, constants and algorithms in the
OpenJDK 21 source. Use it to answer "how does it *really* work?" questions and to reason about performance.

> Tip: read the real source in your IDE (Ctrl/Cmd-click on `HashMap`) or in `$JAVA_HOME/lib/src.zip`.

---

## 1. ArrayList

```java
private static final int DEFAULT_CAPACITY = 10;
private static final Object[] EMPTY_ELEMENTDATA = {};                 // new ArrayList<>(0)
private static final Object[] DEFAULTCAPACITY_EMPTY_ELEMENTDATA = {};  // new ArrayList<>()
transient Object[] elementData;
private int size;
protected transient int modCount;     // inherited from AbstractList
```

### Two different "empty" arrays: why?
They tell the class which growth rule to use on the first `add`:

| Created with | First add grows to | Growth after that |
|---|---|---|
| `new ArrayList<>()` | **10** | 15, 22, 33, … |
| `new ArrayList<>(0)` | **1** | 2, 3, 4, 6, 9, 13, … |

### grow() (Java 21)
```java
private Object[] grow(int minCapacity) {
    int oldCapacity = elementData.length;
    if (oldCapacity > 0 || elementData != DEFAULTCAPACITY_EMPTY_ELEMENTDATA) {
        int newCapacity = ArraysSupport.newLength(oldCapacity,
                minCapacity - oldCapacity,   /* minimum growth */
                oldCapacity >> 1);           /* preferred growth = 50% */
        return elementData = Arrays.copyOf(elementData, newCapacity);
    } else {
        return elementData = new Object[Math.max(DEFAULT_CAPACITY, minCapacity)];
    }
}
```
* `ArraysSupport.newLength` guards against `int` overflow. The soft maximum is `Integer.MAX_VALUE - 8`, because some VMs reserve header words in arrays.
* `Arrays.copyOf` → `System.arraycopy` → an intrinsic (a memmove-like bulk copy). That's why shifting is fast in practice even though it is O(n).

### Why `elementData` is `transient`
Serialization writes only the `size` live elements (`writeObject` loops `0..size`), not the empty tail of the array.

### `modCount` and fail-fast
* Every **structural** change (add, remove, clear, trimToSize, ensureCapacity) does `modCount++`.
* `set()` and `sort()` are not structural. Note that in Java 8+ `ArrayList.sort()` **does** increment modCount, so iterators fail after a sort.
* The `Itr` class stores `expectedModCount` and checks it in `next()` and `remove()`.

### `RandomAccess` marker
`Collections.binarySearch`, `shuffle`, `fill` and similar methods check `list instanceof RandomAccess` to choose between an index loop and an iterator loop. That's why they're efficient on both ArrayList and LinkedList.

### `removeIf` is O(n) in a single pass
Java 8+ `ArrayList.removeIf` works in two steps. It first marks the indexes to remove in a bit set, then compacts the array in one pass. Calling `remove(i)` inside a loop is O(n²); `removeIf` is O(n).

---

## 2. LinkedList

```java
transient int size = 0;
transient Node<E> first;
transient Node<E> last;
private static class Node<E> { E item; Node<E> next; Node<E> prev; }
```
* Every add allocates a 24-byte `Node` (12-byte header + 3 compressed refs, padded) plus the element itself. That costs GC pressure and cache misses.
* `node(int index)` starts from the head when `index < size >> 1`, otherwise from the tail.
* `ListIterator.add/remove` are true O(1) operations. This is the only place where LinkedList actually beats ArrayList.

---

## 3. HashMap — the full picture

### Constants
| Constant | Value | Meaning |
|---|---|---|
| `DEFAULT_INITIAL_CAPACITY` | 16 | `1 << 4` |
| `MAXIMUM_CAPACITY` | 2³⁰ | |
| `DEFAULT_LOAD_FACTOR` | 0.75f | |
| `TREEIFY_THRESHOLD` | 8 | bin becomes a tree at this length |
| `UNTREEIFY_THRESHOLD` | 6 | tree goes back to a list (on resize split) |
| `MIN_TREEIFY_CAPACITY` | 64 | below this, resize instead of treeify |

### Why 8 and 6?
The JDK comments explain it: with a good hash and a load factor of 0.75, the number of nodes in a bin follows a **Poisson distribution (λ ≈ 0.5)**. The chance of a bin holding 8 nodes is about **0.00000006**. So trees only appear with bad hash codes or deliberate attacks. The gap between 8 and 6 (hysteresis) stops a bin from flipping back and forth between list and tree.

### Lazy table, threshold and `tableSizeFor`
```java
new HashMap<>(10)   // table not created yet; threshold = tableSizeFor(10) = 16
put(...)            // resize() creates table[16], threshold = 12
```
`tableSizeFor(c)` returns the next power of two ≥ c, using bit smearing: `n = -1 >>> numberOfLeadingZeros(c - 1)`.

### `putVal` — annotated
```java
final V putVal(int hash, K key, V value, boolean onlyIfAbsent, boolean evict) {
    Node<K,V>[] tab; Node<K,V> p; int n, i;
    if ((tab = table) == null || (n = tab.length) == 0)
        n = (tab = resize()).length;                              // 1. lazy init
    if ((p = tab[i = (n - 1) & hash]) == null)
        tab[i] = newNode(hash, key, value, null);                 // 2. empty bin
    else {
        Node<K,V> e; K k;
        if (p.hash == hash && ((k = p.key) == key || (key != null && key.equals(k))))
            e = p;                                                // 3. first node matches
        else if (p instanceof TreeNode)
            e = ((TreeNode<K,V>)p).putTreeVal(this, tab, hash, key, value);   // 4. tree bin
        else {
            for (int binCount = 0; ; ++binCount) {                // 5. walk the list
                if ((e = p.next) == null) {
                    p.next = newNode(hash, key, value, null);     //    TAIL insert (Java 8+)
                    if (binCount >= TREEIFY_THRESHOLD - 1)
                        treeifyBin(tab, hash);                    //    maybe treeify
                    break;
                }
                if (e.hash == hash && ((k = e.key) == key || (key != null && key.equals(k))))
                    break;
                p = e;
            }
        }
        if (e != null) {                                          // 6. existing key
            V oldValue = e.value;
            if (!onlyIfAbsent || oldValue == null) e.value = value;
            afterNodeAccess(e);                                   //    LinkedHashMap hook
            return oldValue;
        }
    }
    ++modCount;
    if (++size > threshold) resize();                             // 7. grow
    afterNodeInsertion(evict);                                    //    LinkedHashMap hook (LRU eviction)
    return null;
}
```
Notice the comparison order, `hash ==` first, then `==`, then `equals()`. The cheap int compare filters out almost every non-match before the expensive `equals` call.

### How tree bins order keys
> Full step-by-step treatment with runnable traces: [chapter 20 — Treeification Deep Dive](20-Treeification-Deep-Dive.md).

A `TreeNode` bin is a red-black tree ordered by:
1. **hash** value;
2. if the hashes are equal and the keys are the same `Comparable` class, by `compareTo` (found via `comparableClassFor`);
3. otherwise `tieBreakOrder`, which compares class names and then `System.identityHashCode`.

So keys **don't need to be Comparable**. But if they are, a colliding bin stays O(log n) even for identical hash codes. This is part of why `String` keys resist hash-flooding attacks.

`TreeNode` also keeps `next` links, so iteration and splitting still work like a list. A tree node is about twice the size of a normal node.

### resize(): splitting by one bit
```
oldCap = 16  (binary 1_0000)
node.hash & oldCap == 0  → stays in index j          ("lo" list)
node.hash & oldCap != 0  → moves to index j + 16     ("hi" list)
```
Relative order is preserved, with no rehashing and no `hashCode()` calls (the hash is cached in `Node.hash`).

### The Java 7 infinite-loop bug
Java 7 inserted at the **head** of the chain, and `transfer()` reversed chains during a resize. If two threads resized at the same time, the two reversals could link nodes into a **cycle**, and every later `get()` on that bucket spun forever at 100% CPU. Java 8 fixed this side effect by using tail insertion and the lo/hi split, but HashMap is **still not thread-safe**: updates get lost, and size can be wrong.

### Why `hash ^ (hash >>> 16)`?
The index uses only the low bits (`(n-1) & hash`). Keys whose hash codes differ only in the high bits (for example `Float` values, or objects with addresses 64 KB apart) would all collide. XOR-ing the high half into the low half spreads them out with a single cheap operation.

---

## 4. LinkedHashMap

```java
static class Entry<K,V> extends HashMap.Node<K,V> { Entry<K,V> before, after; }
transient LinkedHashMap.Entry<K,V> head, tail;
final boolean accessOrder;
```
HashMap calls three empty hook methods that LinkedHashMap overrides:

| Hook | Called from | LinkedHashMap does |
|---|---|---|
| `afterNodeAccess(e)` | get / put on an existing key | if `accessOrder`, move `e` to the **tail** |
| `afterNodeInsertion(evict)` | after a new key is added | if `removeEldestEntry(head)` → remove the **head** |
| `afterNodeRemoval(e)` | remove | unlink from the doubly linked list |

That's the whole LRU design: **head = least recently used**, **tail = most recently used**.
Iteration walks `head → after → after …`, which is O(size) rather than O(capacity). So iterating a LinkedHashMap is actually faster than iterating a sparse HashMap.

---

## 5. TreeMap — red-black tree

```java
private final Comparator<? super K> comparator;
private transient Entry<K,V> root;
static final class Entry<K,V> { K key; V value; Entry<K,V> left, right, parent; boolean color = BLACK; }
```
TreeMap is a classic CLR (Cormen) red-black tree, with **parent pointers** (needed for `successor()` during iteration).

### fixAfterInsertion: the three cases (x = the new red node)
```
Case 1: uncle is RED     → recolour parent & uncle BLACK, grandparent RED, move x up to grandparent
Case 2: uncle BLACK, x is an "inner" child (zig-zag) → rotate at parent to turn it into case 3
Case 3: uncle BLACK, x is an "outer" child (zig-zig) → recolour parent BLACK, grandparent RED, rotate at grandparent
Finally: root = BLACK
```
```
 Case 3 (left-left):          g(B)                 p(B)
                              /   \               /    \
                           p(R)   u(B)   →     x(R)    g(R)
                           /                              \
                        x(R)                              u(B)
```
* Insert: at most **2 rotations**. Delete: at most **3 rotations**, plus O(log n) recolourings.
* AVL trees are more strictly balanced (faster lookups), but red-black trees do fewer rotations on writes. That's why the JDK, the Linux kernel and C++ `std::map` all use red-black trees.
* `getCeilingEntry` / `getFloorEntry` are single top-down walks, O(log n).
* `subMap`, `headMap` and `tailMap` return **views** (`NavigableSubMap`) that check range bounds on every call. Adding a key outside the range throws `IllegalArgumentException`.

See the LLRB version in [`src/custom/MyTreeMap.java`](../src/main/java/com/javaprep/collections/custom/MyTreeMap.java).

---

## 6. HashSet, LinkedHashSet and TreeSet: thin wrappers
```java
public class HashSet<E> { private transient HashMap<E,Object> map; static final Object PRESENT = new Object(); }
// LinkedHashSet calls a package-private HashSet(int, float, boolean dummy) constructor that creates a LinkedHashMap
public class TreeSet<E> { private transient NavigableMap<E,Object> m; }   // a TreeMap
```

---

## 7. PriorityQueue
```java
transient Object[] queue;      // heap: queue[n] has children queue[2n+1], queue[2n+2]
int size;
private final Comparator<? super E> comparator;
```
* Growth: `oldCap < 64 ? oldCap + 2 : oldCap >> 1` extra, so roughly doubling while small and +50% once large.
* `siftUpComparable` / `siftDownComparable` use the "hole" technique: they shift parents or children into a hole and write `x` once at the end, which saves writes compared with swapping.
* `heapify()` runs `siftDown` from `(size >>> 1) - 1` down to 0. That is **O(n)**: most nodes are near the bottom and sift only a little (the sum of heights is ≤ n).
* `PriorityQueue(Collection)` heapifies in O(n). Adding n elements one at a time is O(n log n).
* Iteration is in array order, not priority order. `removeAt(i)` may need `siftUp` *or* `siftDown`.

---

## 8. ArrayDeque

* **Java 6–8:** power-of-two circular array, using `head = (head - 1) & (elements.length - 1)`, and doubling when `head == tail`. This is what [`MyArrayDeque.java`](../src/main/java/com/javaprep/collections/custom/MyArrayDeque.java) implements; the Java 9+ version is [`MyArrayDequeModern.java`](../src/main/java/com/javaprep/collections/custom/MyArrayDequeModern.java).
* **Java 9+ (rewritten):** any capacity, wrap-around through the `inc(i, modulus)` / `dec(i, modulus)` helpers, and one slot always kept empty. Growth: **double if < 64, else +50%**.
* `null` is forbidden because a `null` slot means "empty". That lets `pollFirst()` return null for an empty deque without a separate size check.

---

## 9. ConcurrentHashMap (Java 8+): the most-asked senior internals question

### Key fields
```java
transient volatile Node<K,V>[] table;
private transient volatile Node<K,V>[] nextTable;   // only during resize
private transient volatile long baseCount;
private transient volatile int sizeCtl;
private transient volatile CounterCell[] counterCells;

static final int MOVED     = -1; // hash of ForwardingNode
static final int TREEBIN   = -2; // hash of TreeBin root holder
static final int RESERVED  = -3; // hash of ReservationNode (computeIfAbsent placeholder)
static final int HASH_BITS = 0x7fffffff; // normal hashes are always >= 0
```

### sizeCtl: one int, several meanings
| Value | Meaning |
|---|---|
| `0` | default, table not created yet |
| `> 0` (before init) | initial capacity to use |
| `-1` | a thread is initialising the table |
| `< -1` | resize in progress (upper bits = resize stamp, lower bits = 1 + number of helping threads) |
| `> 0` (after init) | next resize threshold (`n - n/4` = 0.75n) |

### putVal flow
```mermaid
flowchart TD
    A["putVal(k,v)"] --> N{"k or v null?"} -- yes --> NPE[NullPointerException]
    N -- no --> H["h = spread(k.hashCode())  // (h ^ h>>>16) & HASH_BITS"]
    H --> L{table null?}
    L -- yes --> I["initTable(): CAS sizeCtl to -1, create array"] --> L
    L -- no --> B{"f = tabAt(i) == null?"}
    B -- yes --> C{"casTabAt(i, null, newNode)"}
    C -- success --> CNT
    C -- lost race --> L
    B -- no --> M{"f.hash == MOVED?"}
    M -- yes --> HT["helpTransfer(): join the resize"] --> L
    M -- no --> S["synchronized (f) { re-check f is still head; walk list or TreeBin; insert/replace }"]
    S --> T{"binCount >= 8?"} -- yes --> TB[treeifyBin]
    T --> CNT["addCount(1): CAS baseCount, else CounterCell[]; maybe start resize"]
```

### Why `get()` never locks
`Node.val` and `Node.next` are `volatile`, and the table slots are read with `getReferenceAcquire` (`tabAt`). Writers publish new nodes with `casTabAt` (a release CAS) or inside `synchronized`, which creates a happens-before edge. A reader therefore sees either the old value or the new one, never a half-built node.

### Cooperative resize
* `transfer()` splits the old table into **strides** (at least 16 bins per thread).
* Each finished bin is replaced with a `ForwardingNode` (hash = MOVED) that points to `nextTable`.
* A `get()` that lands on a ForwardingNode is redirected to the new table. A `put()` that lands on one calls `helpTransfer()` and does part of the copying.

### size() and LongAdder-style counting
Many threads doing CAS on one `baseCount` would contend. When a CAS fails, a thread increments its own `CounterCell`, picked by a per-thread probe hash, which avoids false sharing (`@Contended`). `size()` returns `baseCount + Σ cells`, an **estimate** under concurrency. Prefer `mappingCount()`, which returns a `long`.

### Why no null?
In a concurrent map, `get(k) == null` must mean "absent". If null values were allowed you'd need `containsKey(k)` followed by `get(k)`, and another thread could change the map between those two calls. Doug Lea's explanation: ambiguities that are tolerable in non-concurrent maps can't be accommodated in concurrent ones.

### computeIfAbsent and reservations
For an empty bin, CHM CASes in a `ReservationNode`, locks it, and runs your function **while holding the bin lock**. So:
* keep mapping functions **short** and side-effect free;
* **never modify the same map** inside the function. Java 9+ detects this and throws `IllegalStateException: Recursive update`. In Java 8 this could **hang forever** (JDK-8062841).

### Java 7 vs Java 8 CHM
| | Java 7 | Java 8+ |
|--|--|--|
| Structure | `Segment[]` (each a ReentrantLock + mini table) | single `Node[]` table |
| Concurrency level | fixed (default 16 segments) | per-bin, effectively the table size |
| Empty-bin insert | lock segment | CAS, lock-free |
| Collisions | linked list | list, or TreeBin at 8 |
| Resize | per segment | cooperative, multi-threaded |
| size() | try unlocked twice, then lock all segments | baseCount + CounterCells |

See the simplified versions of both in [`src/custom/MyConcurrentHashMap.java`](../src/main/java/com/javaprep/collections/custom/MyConcurrentHashMap.java).

---

## 10. CopyOnWriteArrayList
```java
final transient Object lock = new Object();   // Java 9+ uses synchronized(lock); Java 8 used ReentrantLock
private transient volatile Object[] array;
```
Every mutation runs `synchronized(lock)`, copies the array, modifies the copy, and assigns it with `setArray`, a volatile write that publishes the new array. Iterators (`COWIterator`) capture `array` once. That makes them a snapshot: they never throw CME, and `remove()`, `set()` and `add()` on the iterator throw `UnsupportedOperationException`.

---

## 11. Blocking queues
| Class | Locking | Notes |
|---|---|---|
| `ArrayBlockingQueue` | **one** `ReentrantLock` + `notEmpty` / `notFull` conditions | optional fairness; circular `items[]` with `takeIndex` / `putIndex` |
| `LinkedBlockingQueue` | **two** locks: `putLock` and `takeLock`; `AtomicInteger count` | producers and consumers don't block each other, so higher throughput; allocates a node per element |
| `PriorityBlockingQueue` | one lock; a spin-lock (`allocationSpinLock`) during growth | unbounded |
| `DelayQueue` | wraps a PriorityQueue + "leader" thread pattern | the leader does a timed wait; the others wait indefinitely |
| `SynchronousQueue` | lock-free dual stack/queue (transfer) | capacity 0: a direct hand-off |
| `LinkedTransferQueue` | lock-free dual queue | `transfer()` waits until a consumer receives the item |

Implementation: [`src/custom/MyBlockingQueue.java`](../src/main/java/com/javaprep/collections/custom/MyBlockingQueue.java).

---

## 12. Other maps
* **IdentityHashMap:** **open addressing, linear probing**. Keys and values sit interleaved in a single `Object[] table` (`[k0, v0, k1, v1, …]`). The default expected size is 32; it grows at about 2/3 full.
* **WeakHashMap:** `Entry extends WeakReference<Object>`. Each Entry is registered with a `ReferenceQueue`, and `expungeStaleEntries()` runs on most operations. ⚠️ If a **value** references its own key, the key never becomes weakly reachable, so the entry leaks.
* **EnumMap:** `Object[] vals` indexed by `key.ordinal()`, plus a `keyUniverse`. A `null` value is stored as a `NULL` sentinel object.
* **Hashtable:** `synchronized` methods. Index = `(hash & 0x7FFFFFFF) % tab.length`. Grows to `2n + 1`, which keeps the size odd (prime-ish) because it uses modulo.
* **ConcurrentSkipListMap:** a lock-free skip list (Fraser–Harris style), with index levels chosen randomly (each level with probability ½). Expected O(log n). Deleted nodes get a **marker node** before they're unlinked, so concurrent inserts can't be lost.

---

## 13. Memory footprint (64-bit JVM, compressed oops, typical)
| Object | Approx. bytes |
|---|---|
| Object header | 12 (rounded to 16) |
| `Integer` | 16 |
| `ArrayList` per element | 4 (reference) + the element |
| `LinkedList.Node` | 24 + element |
| `HashMap.Node` | 32 + key + value |
| `HashMap.TreeNode` | 56 + key + value |
| `LinkedHashMap.Entry` | 40 + key + value |
| `TreeMap.Entry` | 40 + key + value |
| `HashMap` with 1M `Integer → Integer` | ~ 32 MB (nodes) + 8 MB (table of 2²¹ slots) + 32 MB (boxed Integers) ≈ **72 MB** |
| `int[]` of 1M | ~ 4 MB |

**Takeaway:** for large numeric data, boxing plus node overhead can be 10–20× the raw data. For big numeric workloads use primitive collections (Eclipse Collections, fastutil, HPPC, Koloboke) or arrays. Measure with JOL (`org.openjdk.jol`).

➡️ Next: [17 — Custom Implementations](17-Custom-Implementations.md) · Also: [20 — Treeification](20-Treeification-Deep-Dive.md) · [21 — Java 8 → 27 features](21-Modern-Java-Collections-8-to-27.md)

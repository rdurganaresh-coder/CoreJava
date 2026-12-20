# 17 — Custom Implementations (Build Them Yourself)

"Implement your own ArrayList / HashMap / LRU cache / blocking queue" is one of the most common interview rounds at every level. Every implementation in [`src/custom/`](../src/main/java/com/javaprep/collections/custom/) is:
* written the way the JDK does it, with the JDK's design choices explained in comments;
* **self-tested against the real JDK class** with tens of thousands of random operations.

```bash
cd src/custom
javac *.java
java MyArrayList        # or any other class name below
```

| # | File | Mirrors | Key techniques | Test |
|---|------|---------|----------------|------|
| 1 | [MyArrayList.java](../src/main/java/com/javaprep/collections/custom/MyArrayList.java) | `ArrayList` (Java 8–21) | two empty-array sentinels, overflow-safe `newLength` growth, bitmap `removeIf`, `sort`/`replaceAll` modCount, Java 21 sequenced methods + `reversed()` view, fail-fast iterator | 60k random ops |
| 2 | [MyLinkedList.java](../src/main/java/com/javaprep/collections/custom/MyLinkedList.java) | `LinkedList` | link/unlink primitives, nearest-end traversal, in-place `reverse()`, `middle()` with slow/fast pointers | 20k random ops |
| 3 | [CustomHashMap.java](../src/main/java/com/javaprep/collections/custom/CustomHashMap.java) | `HashMap` (Java 8–21) | hash spreading, `tableSizeFor`, tail insert, **treeify / untreeify / tree split** (red-black bins), compute/merge family with Java 9 CME checks, `newHashMap` (19), LinkedHashMap hooks | 200k random ops with forced collisions + RB invariant checks |
| 3b | [MyLinkedHashMap.java](../src/main/java/com/javaprep/collections/custom/MyLinkedHashMap.java) | `LinkedHashMap` | extends CustomHashMap through `newNode`/`afterNodeAccess`/`afterNodeInsertion`/`afterNodeRemoval`; access order; LRU; Java 21 `putFirst`/`putLast`/`pollFirstEntry` | 2 × 150k random ops |
| 4 | [MyHashSet.java](../src/main/java/com/javaprep/collections/custom/MyHashSet.java) | `HashSet` | backed by a map with a `PRESENT` dummy value | 50k random ops |
| 5 | [MyArrayDeque.java](../src/main/java/com/javaprep/collections/custom/MyArrayDeque.java) | `ArrayDeque` (Java 6–8 design) | circular buffer, bit-mask wrap, doubling | 100k random ops |
| 5b | [MyArrayDequeModern.java](../src/main/java/com/javaprep/collections/custom/MyArrayDequeModern.java) | `ArrayDeque` (Java 9+ design) | any capacity, `inc`/`dec` wrap, one spare slot, +2/double then +50% growth, one-shot `addAll` growth | 200k random ops |
| 6 | [MyPriorityQueue.java](../src/main/java/com/javaprep/collections/custom/MyPriorityQueue.java) | `PriorityQueue` | binary heap, siftUp/siftDown with "hole", O(n) heapify, `removeAt` | 100k random ops |
| 7 | [MyTreeMap.java](../src/main/java/com/javaprep/collections/custom/MyTreeMap.java) | `TreeMap` | left-leaning red-black tree: rotations, colour flips, delete, floor/ceiling, rank | 60k random ops + invariant check |
| 8 | [MyConcurrentHashMap.java](../src/main/java/com/javaprep/collections/custom/MyConcurrentHashMap.java) | `ConcurrentHashMap` (Java 7 and 8+ styles) | lock striping; CAS on empty bin + `synchronized` on bin head; **cooperative resize** (strides, `ForwardingNode`, `helpTransfer`); **TreeBin** with `lockState` so readers never block; untreeify; `LongAdder` size | 8 threads × 50k merges from capacity 2; 6 writers + 2 lock-free readers on colliding keys |
| 9 | [MyBlockingQueue.java](../src/main/java/com/javaprep/collections/custom/MyBlockingQueue.java) | `ArrayBlockingQueue` | `ReentrantLock` + 2 `Condition`s, timed offer/poll, wait/notifyAll version | 4 producers + 4 consumers |
| 10 | [MyCopyOnWriteArrayList.java](../src/main/java/com/javaprep/collections/custom/MyCopyOnWriteArrayList.java) | `CopyOnWriteArrayList` | volatile array, copy-on-write under lock, snapshot iterator | concurrent readers/writers |
| 11 | [MyStackAndQueue.java](../src/main/java/com/javaprep/collections/custom/MyStackAndQueue.java) | `Stack`/`Queue` puzzles | array stack, queue with 2 stacks, stack with 1 queue, circular queue | demo |
| 12 | [LRUCache.java](../src/main/java/com/javaprep/collections/solutions/LRUCache.java) | `LinkedHashMap` LRU | HashMap + doubly linked list with sentinels | demo |
| 13 | [MyImmutableCollections.java](../src/main/java/com/javaprep/collections/custom/MyImmutableCollections.java) | `List.of` / `Set.of` / `Map.of` (Java 9–16) | `List12` fields, `ListN`, open-addressing `SetN`/`MapN` with linear probing, SALT-randomised iteration, zero-copy `copyOf`, nulls-allowed `toList` | 2,000 random sets/maps vs JDK |
| 14 | [MyGatherers.java](../src/main/java/com/javaprep/collections/custom/MyGatherers.java) | Stream Gatherers (JDK 24) | initializer/integrator/finisher, lazy pull-based driver, short-circuit, `windowFixed`, `windowSliding`, `fold`, `scan`, `mapConcurrent` on virtual threads, custom `distinctBy` | 2,000 random inputs vs reference |
| 15 | [MyLazyCollections.java](../src/main/java/com/javaprep/collections/custom/MyLazyCollections.java) | `LazyConstant`, `List/Map/Set.ofLazy` (JDK 25–27) | per-slot at-most-once init, volatile fast path, null rejection, re-entrancy detection | 16 threads × 1,000 slots: exactly 1,000 computations |

---

## 1. MyArrayList: what interviewers check

```mermaid
flowchart LR
    A["add(e)"] --> B{"size == length?"}
    B -- yes --> G["grow: newCap = old + old>>1<br/>Arrays.copyOf"] --> W
    B -- no --> W["elementData[size++] = e; modCount++"]
```
Checklist:
1. **Bounds checks.** `get` / `set` / `remove` need `0 ≤ i < size`; `add(i, e)` needs `0 ≤ i ≤ size`.
2. **Shift correctly.** `System.arraycopy(a, i, a, i + 1, size - i)` to insert, `(a, i + 1, a, i, size - i - 1)` to remove.
3. **`elementData[--size] = null`** after a remove. Without it you have a memory leak: the array still holds a reference to the removed object, so it can't be garbage-collected.
4. **Fail-fast iterator.** `expectedModCount` is checked in `next()`, and `iterator.remove()` re-syncs it.
5. Generics: `Object[]` storage with an unchecked cast on read (you can't write `new E[]`).

## 2. MyLinkedList
Edge cases interviewers love: removing the **only** node (both `first` and `last` must become null), removing the head, and removing the tail.
The four primitives `linkFirst`, `linkLast`, `linkBefore` and `unlink` are all you need; every public method calls one of them.

```
unlink(x):   prev.next = next   (or first = next if x was the head)
             next.prev = prev   (or last  = prev if x was the tail)
             x.item = x.prev = x.next = null   // help GC
```

## 3. CustomHashMap
```
put(k, v)
  h = hash(k) = k.hashCode() ^ (h >>> 16)       // null → 0
  i = h & (cap - 1)
  walk bucket i: same hash && equals → replace & return old
  else insert node; if ++size > cap * 0.75 → resize (double; split by h & oldCap)
```
**Treeification is implemented.** A bin is treeified when its 9th node is added and the table has ≥ 64 buckets; it untreeifies at ≤ 6 nodes (on remove or on a resize split). The full walkthrough with real output is in [chapter 20](20-Treeification-Deep-Dive.md).

**Follow-ups to prepare for:**
* *Why resize instead of treeify below 64 buckets?* In a small table, collisions are usually caused by size, not by a bad hash; doubling is cheaper than building a tree.
* *How would you make it thread-safe?* See #8.
* *Open addressing instead of chaining?* Store keys in the array itself and probe `i, i+1, …`. Deletion needs **tombstones**. `IdentityHashMap` and `ThreadLocalMap` work this way.

## 4. MyHashSet
One line of design: `add(e) = map.put(e, PRESENT) == null`. Interviewers ask this to check that you know HashSet is a HashMap underneath.

## 5. MyArrayDeque
```
capacity 8, after addLast(C,D) and addFirst(B,A):
 index:  0   1   2   3   4   5   6   7
       [ C | D |   |   |   |   | A | B ]
                 T               H
size = (tail - head) & (cap - 1) = (2 - 6) & 7 = 4
```
When `head == tail` after an add, the buffer is full. Copy `[head..end]` and `[0..head)` into a new array twice as large.

## 6. MyPriorityQueue
```
offer 1 into [5,10,30,40,20]:
           5                5              1
         /   \            /   \          /   \
       10     30   →    10     1    →  10     5
      /  \   /         /  \   /        /  \   /
     40  20 [1]       40  20 30       40  20 30
```
* **Why is heapify O(n)?** Half the nodes are leaves (0 work), a quarter sift at most 1 level, an eighth at most 2… The sum n/4·1 + n/8·2 + … ≤ n.
* **Top-k pattern:** keep a min-heap of size k. Its root is the k-th largest element.

## 7. MyTreeMap (LLRB)
```
insert 1..10 in sorted order:
   plain BST height = 10 (a linked list)
   LLRB height      = 4
```
Three fix-ups after every insert (bottom-up):
```
right link red, left black  → rotateLeft
left red and left.left red  → rotateRight
both children red           → flipColors
```
Bonus: subtree `size` fields give `rank(key)` / `select(i)` in O(log n), which `java.util.TreeMap` doesn't offer. Good to mention in an interview ("order-statistic tree").

## 8. MyConcurrentHashMap
```
StripedMap (Java 7 idea):        [lock0|map0] [lock1|map1] ... [lock15|map15]
                                  key → stripe = spread(hash) % 16

CasMap (Java 8 idea):            AtomicReferenceArray<Node> bins
   empty bin   → compareAndSet(null, node)   ← no lock
   occupied    → synchronized(headNode) { re-check head; walk; insert }
   get         → volatile reads only
   size        → LongAdder
```
The test runs 8 threads × 50,000 `merge(k, 1, sum)` calls. Both custom maps and the JDK map reach exactly 400,000. A plain `HashMap` loses updates.

## 9. MyBlockingQueue
```java
lock.lockInterruptibly();
try {
    while (count == items.length) notFull.await();   // WHILE, not IF
    enqueue(e);                                       // signals notEmpty
} finally { lock.unlock(); }
```
Why two Conditions instead of `wait`/`notifyAll`? With a single monitor, `notify()` can wake the *wrong kind* of thread (a producer waking a producer). So you're forced to use `notifyAll()`, which causes a thundering herd. Separate conditions let you `signal()` exactly the side that can make progress.

## 10. MyCopyOnWriteArrayList
* Reads cost one volatile read. Writes cost O(n) to copy.
* The iterator is a snapshot, so it never throws CME and never sees later writes.
* Use it for listener lists, routing tables, feature flags: data that is read millions of times and written rarely.

## 11. Stack and queue puzzles
* **Queue using two stacks:** amortized O(1), since every element moves from the inbox to the outbox at most once.
* **Stack using one queue:** after `offer`, rotate the previous `size-1` elements behind the new one.
* **Circular queue:** `rear = (head + count - 1) % cap`. Track `count` so you can tell full from empty.

---

## Interview tips for "implement X" rounds
1. **State the invariants first**, for example "size ≤ capacity, elements in `[0, size)`, and the rest null".
2. Start with the **core operations** (add, get, remove), then iteration, then the extras.
3. Talk about **complexity** and **trade-offs** as you go, for example "1.5× growth balances wasted memory against copy frequency".
4. Mention **what the JDK does differently** and why (overflow-safe growth, treeification, modCount).
5. Finish by **testing**: empty structure, one element, boundary indexes, and duplicates. Comparing against the JDK class with random operations (as these files do) is a strong signal at senior level.

➡️ Next: [18 — Interview Questions: Tricky Outputs & 100 Q&A](18-Interview-Questions-Complete.md)

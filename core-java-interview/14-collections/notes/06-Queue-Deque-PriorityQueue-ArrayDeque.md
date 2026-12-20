# 06 — Queue, Deque, PriorityQueue, ArrayDeque

## 1. Queue interface (FIFO)

```
   offer() ──►  tail [ E | D | C | B | A ] head  ──► poll()
```

Each operation comes in **two forms**:

| Operation | Throws exception | Returns special value |
|-----------|------------------|-----------------------|
| Insert | `add(e)` → `IllegalStateException` if full | `offer(e)` → `false` if full |
| Remove | `remove()` → `NoSuchElementException` | `poll()` → `null` |
| Examine | `element()` → `NoSuchElementException` | `peek()` → `null` |

> Prefer `offer/poll/peek` — they don't throw on empty/full queues.

```mermaid
graph TD
    Queue --> PriorityQueue
    Queue --> Deque
    Queue --> BlockingQueue
    Deque --> ArrayDeque
    Deque --> LinkedList
    BlockingQueue --> ArrayBlockingQueue
    BlockingQueue --> LinkedBlockingQueue
    BlockingQueue --> PriorityBlockingQueue
    BlockingQueue --> DelayQueue
    BlockingQueue --> SynchronousQueue
    Deque --> BlockingDeque --> LinkedBlockingDeque
```

---

## 2. Deque interface (double-ended queue)

```
 offerFirst/push ─►┌───┬───┬───┬───┐◄─ offerLast/offer
  pollFirst/pop ◄──│ A │ B │ C │ D │──► pollLast
      peekFirst    └───┴───┴───┴───┘    peekLast
                   head            tail
```

| | First (head) — throws | First — special | Last (tail) — throws | Last — special |
|--|--|--|--|--|
| Insert | `addFirst(e)` | `offerFirst(e)` | `addLast(e)` | `offerLast(e)` |
| Remove | `removeFirst()` | `pollFirst()` | `removeLast()` | `pollLast()` |
| Examine | `getFirst()` | `peekFirst()` | `getLast()` | `peekLast()` |

| Queue method | = Deque | Stack method | = Deque |
|---|---|---|---|
| `offer(e)` | `offerLast(e)` | `push(e)` | `addFirst(e)` |
| `poll()` | `pollFirst()` | `pop()` | `removeFirst()` |
| `peek()` | `peekFirst()` | `peek()` | `peekFirst()` |

Other: `removeFirstOccurrence(o)`, `removeLastOccurrence(o)`, `descendingIterator()`, `contains`, `size`, `iterator`, `reversed()` (21).

---

## 3. ArrayDeque — Circular Array

* Resizable **circular buffer**; capacity always grows (doubles when small, +50% when large).
* **No nulls** (null is used internally to mark empty slots).
* Faster than `Stack` (no locks) and `LinkedList` (no node allocation). **Best choice for stack AND queue.**

```
capacity 8, head = 6, tail = 2  (wraps around)
 index:  0   1   2   3   4   5   6   7
       [ C | D |   |   |   |   | A | B ]
                 ▲tail           ▲head
 Logical order: A B C D

addFirst(x): head = (head - 1) & (cap-1);  elements[head] = x
addLast(x):  elements[tail] = x; tail = (tail + 1) & (cap-1)
if head == tail → grow
```

```java
Deque<Integer> dq = new ArrayDeque<>();
dq.offerLast(1); dq.offerLast(2); dq.offerFirst(0);  // [0, 1, 2]
dq.pollLast();   // 2
dq.peekFirst();  // 0

// as a stack
Deque<Character> stack = new ArrayDeque<>();
stack.push('('); stack.pop();

// as a queue (BFS)
Queue<int[]> q = new ArrayDeque<>();
q.offer(new int[]{0, 0});
while (!q.isEmpty()) { int[] cell = q.poll(); /* ... */ }
```

| Constructor | |
|---|---|
| `ArrayDeque()` | initial 16 |
| `ArrayDeque(int numElements)` | |
| `ArrayDeque(Collection c)` | |

All operations at both ends: **O(1) amortized**. `contains`/`remove(Object)`: O(n).

---

## 4. PriorityQueue — Binary Heap

* Elements ordered by **priority** (natural order = **min-heap**, or a `Comparator`).
* `peek()` gives the smallest in **O(1)**; `offer/poll` are **O(log n)**.
* Backed by an array storing a **complete binary tree**:
  for index `i`: parent `(i-1)/2`, left child `2i+1`, right child `2i+2`.
* **Iteration order is NOT sorted** — only the head is guaranteed to be minimum.
* No nulls. Not thread-safe (`PriorityBlockingQueue` is).

```
Min-heap after offering 40, 10, 30, 5, 20:

            5               array: [5, 10, 30, 40, 20]
          /   \                     0   1   2   3   4
        10     30
       /  \
     40    20
```

### offer(e) → sift-up
```mermaid
flowchart TD
    A[Place e at end of array] --> B{e < parent?}
    B -- yes --> C[swap with parent] --> B
    B -- no --> D[done O log n]
```
### poll() → sift-down
```mermaid
flowchart TD
    A[Save root as result] --> B[Move last element to root]
    B --> C{larger than smaller child?}
    C -- yes --> D[swap with smaller child] --> C
    C -- no --> E[return result]
```

### Constructors
| Constructor | |
|---|---|
| `PriorityQueue()` | capacity 11, natural order |
| `PriorityQueue(int cap)` | |
| `PriorityQueue(Comparator c)` | |
| `PriorityQueue(int cap, Comparator c)` | |
| `PriorityQueue(Collection c)` / `(PriorityQueue)` / `(SortedSet)` | heapify O(n) |

### Methods
| Method | Time | Description |
|--------|------|-------------|
| `offer(e)` / `add(e)` | O(log n) | insert |
| `poll()` / `remove()` | O(log n) | remove min (head) |
| `peek()` / `element()` | O(1) | view min |
| `remove(Object o)` | O(n) | remove arbitrary element |
| `contains(Object o)` | O(n) | |
| `size()`, `clear()`, `toArray()`, `iterator()` | | iterator is **not** sorted |
| `comparator()` | O(1) | |
| `removeIf`, `removeAll`, `retainAll`, `forEach` | O(n) | |

```java
PriorityQueue<Integer> minHeap = new PriorityQueue<>();
PriorityQueue<Integer> maxHeap = new PriorityQueue<>(Comparator.reverseOrder());
PriorityQueue<int[]> byDist = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));

minHeap.addAll(List.of(40, 10, 30, 5, 20));
System.out.println(minHeap);        // [5, 10, 30, 40, 20]  ← heap layout, not sorted!
while (!minHeap.isEmpty()) System.out.print(minHeap.poll() + " ");  // 5 10 20 30 40
```

### Typical uses
* Top-K elements (keep a min-heap of size K) → see [`solutions/TopKFrequent.java`](../src/main/java/com/javaprep/collections/solutions/TopKFrequent.java)
* Dijkstra shortest path, task schedulers, merge K sorted lists → [`MergeKSortedLists.java`](../src/main/java/com/javaprep/collections/solutions/MergeKSortedLists.java)
* Running median (two heaps)

---

## 5. Comparison
| | ArrayDeque | LinkedList | PriorityQueue | Stack |
|--|--|--|--|--|
| Order | FIFO/LIFO | FIFO/LIFO | Priority | LIFO |
| null | ❌ | ✅ | ❌ | ✅ |
| Ends O(1) | ✅ | ✅ | head peek O(1) | top O(1) |
| Memory | compact | node per element | compact | compact |
| Thread-safe | ❌ | ❌ | ❌ | ✅ (sync) |

▶️ Code: [`src/demos/QueueDequeDemo.java`](../src/main/java/com/javaprep/collections/demos/QueueDequeDemo.java)
➡️ Next: [07 — HashMap](07-HashMap.md)

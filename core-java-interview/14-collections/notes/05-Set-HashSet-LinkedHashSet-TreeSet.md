# 05 — Set Interface: HashSet, LinkedHashSet, TreeSet, EnumSet

## 1. The `Set` contract
* **No duplicate elements** (as decided by `equals()`/`hashCode()` or `compareTo()`).
* At most one `null` (HashSet/LinkedHashSet); TreeSet allows none (with natural ordering).
* `Set` adds **no new methods** over `Collection`; it strengthens the contract of `add`, `equals`, `hashCode`.
* `Set.equals`: two sets are equal if they contain the same elements, regardless of implementation.

```mermaid
graph TD
    Set --> HashSet --> LinkedHashSet
    Set --> SortedSet --> NavigableSet --> TreeSet
    Set --> EnumSet
    Set --> CopyOnWriteArraySet
    NavigableSet --> ConcurrentSkipListSet
```

| | HashSet | LinkedHashSet | TreeSet |
|--|--|--|--|
| Backed by | `HashMap` | `LinkedHashMap` | `TreeMap` (Red-Black tree) |
| Order | None | Insertion order | Sorted (natural/comparator) |
| add/remove/contains | O(1) avg | O(1) avg | O(log n) |
| null | 1 allowed | 1 allowed | ❌ NPE |
| Requires | `equals` + `hashCode` | same | `Comparable` or `Comparator` |
| Extra API | — | `SequencedSet` (21) | `NavigableSet` range methods |

---

## 2. HashSet — Internal Working

`HashSet` is literally a wrapper around a `HashMap` where your element is the **key** and a dummy constant is the value:

```java
private transient HashMap<E,Object> map;
private static final Object PRESENT = new Object();

public boolean add(E e) { return map.put(e, PRESENT) == null; }
public boolean remove(Object o) { return map.remove(o) == PRESENT; }
public boolean contains(Object o) { return map.containsKey(o); }
```

```mermaid
flowchart LR
    A["set.add('Apple')"] --> B["hash = 'Apple'.hashCode() ^ (h >>> 16)"]
    B --> C["index = hash & (n-1)"]
    C --> D{bucket empty?}
    D -- yes --> E[store node → return true]
    D -- no --> F{"any node equals('Apple')?"}
    F -- yes --> G[duplicate → return false]
    F -- no --> H[append to bucket chain → true]
```
(See [07 — HashMap](07-HashMap.md) for full bucket/treeify/resize details.)

### Constructors
| Constructor | Notes |
|---|---|
| `HashSet()` | capacity 16, load factor 0.75 |
| `HashSet(int initialCapacity)` | |
| `HashSet(int initialCapacity, float loadFactor)` | |
| `HashSet(Collection c)` | |
| `HashSet.newHashSet(int numElements)` | Java 19 — sizes correctly for n elements |

### HashSet methods
| Method | Returns | Time |
|--------|---------|------|
| `add(E)` | `false` if already present | O(1) |
| `remove(Object)` | `boolean` | O(1) |
| `contains(Object)` | `boolean` | O(1) |
| `size()`, `isEmpty()`, `clear()` | | |
| `iterator()` | order unpredictable, fail-fast | |
| `addAll` (union), `retainAll` (intersection), `removeAll` (difference), `containsAll` (subset) | | |
| `removeIf`, `forEach`, `stream`, `toArray`, `clone` | | |

### Set operations
```java
Set<Integer> a = new HashSet<>(Set.of(1, 2, 3, 4));
Set<Integer> b = Set.of(3, 4, 5);

Set<Integer> union = new HashSet<>(a);        union.addAll(b);     // [1,2,3,4,5]
Set<Integer> inter = new HashSet<>(a);        inter.retainAll(b);  // [3,4]
Set<Integer> diff  = new HashSet<>(a);        diff.removeAll(b);   // [1,2]
boolean subset = a.containsAll(Set.of(1, 2));                       // true
```

### ⚠️ Mutable objects in a HashSet
```java
class P { int x; /* equals/hashCode use x */ }
P p = new P(1); set.add(p);
p.x = 99;               // hashCode changed!
set.contains(p);        // false — object is "lost" in the wrong bucket
```
**Rule:** never mutate fields used in `hashCode()` while the object is in a hash collection.

---

## 3. LinkedHashSet
```java
public class LinkedHashSet<E> extends HashSet<E> implements SequencedSet<E>
```
* HashSet + a **doubly-linked list through all entries** → predictable **insertion-order** iteration.
* Re-inserting an existing element does **not** change its position.

```
Hash table (buckets)            Linked list (iteration order)
[0] → "C"                       head → "B" ⇄ "A" ⇄ "C" ← tail
[1] →
[2] → "A" → "B"
```

Java 21 methods: `addFirst`, `addLast` (moves to that end), `getFirst`, `getLast`, `removeFirst`, `removeLast`, `reversed()`.

```java
Set<String> lhs = new LinkedHashSet<>(List.of("B", "A", "C", "A"));
System.out.println(lhs);  // [B, A, C] — duplicates removed, order kept
```
**Classic use:** remove duplicates from a list while keeping order:
`new ArrayList<>(new LinkedHashSet<>(list))`.

---

## 4. TreeSet — Sorted Set (Red-Black Tree)
```java
public class TreeSet<E> extends AbstractSet<E> implements NavigableSet<E>, Cloneable, Serializable
```
* Backed by `TreeMap` → **self-balancing Red-Black tree** → height ≤ 2·log₂(n+1).
* Elements sorted by `compareTo()` (natural) or a `Comparator`.
* Uniqueness decided by **`compare() == 0`**, not by `equals()`!

```
          ┌────(40)B────┐
      ┌─(20)R─┐       ┌─(60)R─┐
    (10)B   (30)B   (50)B   (70)B          R = red, B = black
In-order traversal = 10 20 30 40 50 60 70 (sorted)
```

### Constructors
| Constructor | |
|---|---|
| `TreeSet()` | natural ordering |
| `TreeSet(Comparator<? super E> c)` | custom ordering |
| `TreeSet(Collection c)` | |
| `TreeSet(SortedSet s)` | same ordering as s |

### SortedSet methods
| Method | Description |
|--------|-------------|
| `first()` / `last()` | Lowest / highest — `NoSuchElementException` if empty |
| `headSet(to)` | Elements **< to** (view) |
| `tailSet(from)` | Elements **≥ from** (view) |
| `subSet(from, to)` | `from ≤ e < to` (view) |
| `comparator()` | Comparator used, or `null` for natural |

### NavigableSet methods
| Method | Returns |
|--------|---------|
| `lower(e)` | greatest element **<** e, or null |
| `floor(e)` | greatest element **≤** e, or null |
| `ceiling(e)` | smallest element **≥** e, or null |
| `higher(e)` | smallest element **>** e, or null |
| `pollFirst()` / `pollLast()` | remove & return lowest / highest (null if empty) |
| `descendingSet()` | reverse-order view |
| `descendingIterator()` | |
| `headSet(to, inclusive)` / `tailSet(from, inclusive)` / `subSet(from, fi, to, ti)` | inclusive control |

```
Set: [10, 20, 30, 40, 50]
lower(30)=20   floor(30)=30   ceiling(35)=40   higher(30)=40
headSet(30)=[10,20]   tailSet(30)=[30,40,50]   subSet(20,40)=[20,30]
```

```java
TreeSet<Integer> ts = new TreeSet<>(List.of(50, 10, 40, 20, 30));
ts.first();          // 10
ts.ceiling(25);      // 30
ts.headSet(30, true);// [10, 20, 30]
ts.descendingSet();  // [50, 40, 30, 20, 10]

TreeSet<String> byLen = new TreeSet<>(Comparator.comparing(String::length));
byLen.addAll(List.of("aa", "b", "cc"));  // [b, aa] — "cc" dropped! same length → compare==0
```
⚠️ To avoid the above, break ties: `comparing(String::length).thenComparing(Comparator.naturalOrder())`.

---

## 5. EnumSet
* Specialized for enum types; internally a **bit vector** (`long` for ≤64 constants) → extremely fast and compact.
* Iterates in **declaration order**; no nulls.

| Factory | Example |
|---------|---------|
| `EnumSet.of(e1, e2...)` | `EnumSet.of(Day.MON, Day.FRI)` |
| `EnumSet.allOf(Day.class)` | all constants |
| `EnumSet.noneOf(Day.class)` | empty |
| `EnumSet.range(MON, WED)` | MON, TUE, WED |
| `EnumSet.complementOf(set)` | everything not in set |
| `EnumSet.copyOf(collection)` | |

---

## 6. Which Set?
* Just uniqueness, fastest → **HashSet**
* Uniqueness + keep insertion order → **LinkedHashSet**
* Sorted / range queries / nearest value → **TreeSet**
* Enum flags → **EnumSet**
* Thread-safe → `ConcurrentHashMap.newKeySet()` or `ConcurrentSkipListSet`

▶️ Code: [`src/demos/SetDemo.java`](../src/main/java/com/javaprep/collections/demos/SetDemo.java)
➡️ Next: [06 — Queue & Deque](06-Queue-Deque-PriorityQueue-ArrayDeque.md)

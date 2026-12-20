# 08 — LinkedHashMap, TreeMap, Hashtable, EnumMap, WeakHashMap, IdentityHashMap

## 1. LinkedHashMap

```java
public class LinkedHashMap<K,V> extends HashMap<K,V> implements SequencedMap<K,V>
```
HashMap + a **doubly linked list** running through all entries.

```
 Buckets (HashMap)               before/after links (iteration order)
 [0] → E("C")                     head ─► A ⇄ B ⇄ C ◄─ tail
 [1] → E("A") → E("B")
```
```java
static class Entry<K,V> extends HashMap.Node<K,V> {
    Entry<K,V> before, after;
}
```

### Two orders
| Constructor | Order |
|---|---|
| `new LinkedHashMap<>()` | **insertion order** (re-put doesn't move key) |
| `new LinkedHashMap<>(16, 0.75f, true)` | **access order** — `get`/`put` moves entry to the tail (most recently used) |

### The LRU hook
```java
protected boolean removeEldestEntry(Map.Entry<K,V> eldest)  // called after every put
```
```java
class LRU<K,V> extends LinkedHashMap<K,V> {
    private final int cap;
    LRU(int cap) { super(cap, 0.75f, true); this.cap = cap; }
    @Override protected boolean removeEldestEntry(Map.Entry<K,V> e) { return size() > cap; }
}
```
```mermaid
sequenceDiagram
    participant C as LRU(cap=2)
    Note over C: put(1), put(2) → [1,2]
    Note over C: get(1) → [2,1] (1 moved to tail)
    Note over C: put(3) → [2,1,3] → evict eldest 2 → [1,3]
```

Java 21 `SequencedMap` methods: `firstEntry()`, `lastEntry()`, `pollFirstEntry()`, `pollLastEntry()`, `putFirst()`, `putLast()`, `reversed()`, `sequencedKeySet()`, `sequencedValues()`, `sequencedEntrySet()`.

---

## 2. TreeMap — Sorted Map (Red-Black Tree)

```java
public class TreeMap<K,V> extends AbstractMap<K,V> implements NavigableMap<K,V>, Cloneable, Serializable
```
* Keys kept **sorted** (natural order or `Comparator`).
* `get/put/remove/containsKey`: **O(log n)**.
* **No null keys** (natural order); null values OK.
* Key uniqueness based on `compareTo`/`compare`, not `equals`.

### Red-Black tree rules
1. Every node is red or black. 2. Root is black. 3. No two reds in a row.
4. Every path root → null has the same number of black nodes.
→ Longest path ≤ 2× shortest → height O(log n). Rebalancing by **rotations + recoloring** after insert/delete.

```
put 10, 20, 30 into a plain BST → skewed:     Red-Black after left-rotation:
10                                                    20(B)
  \                                                  /    \
   20                                             10(R)   30(R)
     \
      30
```

### SortedMap methods
| Method | Description |
|--------|-------------|
| `firstKey()` / `lastKey()` | lowest / highest key |
| `headMap(toKey)` | keys **< toKey** (view) |
| `tailMap(fromKey)` | keys **≥ fromKey** (view) |
| `subMap(from, to)` | from ≤ key < to (view) |
| `comparator()` | |

### NavigableMap methods
| Method | Returns |
|--------|---------|
| `lowerKey(k)` / `lowerEntry(k)` | greatest **<** k |
| `floorKey(k)` / `floorEntry(k)` | greatest **≤** k |
| `ceilingKey(k)` / `ceilingEntry(k)` | smallest **≥** k |
| `higherKey(k)` / `higherEntry(k)` | smallest **>** k |
| `firstEntry()` / `lastEntry()` | |
| `pollFirstEntry()` / `pollLastEntry()` | remove & return |
| `descendingMap()` / `descendingKeySet()` / `navigableKeySet()` | |
| `headMap(to, incl)` / `tailMap(from, incl)` / `subMap(f, fi, t, ti)` | |

```java
TreeMap<Integer, String> grades = new TreeMap<>(Map.of(90, "A", 80, "B", 70, "C", 60, "D"));
grades.floorEntry(85).getValue();   // "B"  → score 85 gets grade B
grades.ceilingKey(75);              // 80
grades.headMap(80);                 // {60=D, 70=C}
grades.descendingMap();             // {90=A, 80=B, 70=C, 60=D}
```
Uses: leaderboards, time-series lookup ("price at time t"), interval scheduling, range counting.

---

## 3. Hashtable (legacy)
```java
public class Hashtable<K,V> extends Dictionary<K,V> implements Map<K,V>, Cloneable, Serializable
```
* JDK 1.0; **all methods synchronized** (one lock for the whole table).
* **No null keys or values** → `NullPointerException`.
* Default capacity **11**, grows `2n + 1`; index = `(hash & 0x7FFFFFFF) % length`.
* Legacy methods: `elements()`, `keys()` (Enumerations), `contains(value)`, `rehash()`.
* `Properties` extends Hashtable (config files: `load`, `getProperty`, `setProperty`, `store`).

### HashMap vs Hashtable vs ConcurrentHashMap
| | HashMap | Hashtable | ConcurrentHashMap |
|--|--|--|--|
| Thread-safe | ❌ | ✅ (one global lock) | ✅ (CAS + per-bucket locks) |
| Null key/value | 1 key / many values | ❌ | ❌ |
| Iterator | fail-fast | fail-fast (Enumeration not) | weakly consistent |
| Performance | best (single thread) | poor under contention | excellent concurrent |
| Since | 1.2 | 1.0 | 1.5 |

---

## 4. EnumMap
* Keys must be a single enum type; internally an **array indexed by `ordinal()`** → very fast, compact.
* Iterates in enum declaration order. No null keys.
```java
enum Day { MON, TUE, WED }
EnumMap<Day, String> plan = new EnumMap<>(Day.class);
plan.put(Day.WED, "Gym"); plan.put(Day.MON, "Work");
System.out.println(plan);   // {MON=Work, WED=Gym}
```

## 5. WeakHashMap
* Keys held by **weak references** → an entry is removed automatically once the key is no longer strongly referenced elsewhere and GC runs.
* Use for caches / metadata attached to objects without causing memory leaks.
```java
WeakHashMap<Object, String> cache = new WeakHashMap<>();
Object key = new Object(); cache.put(key, "data");
key = null; System.gc();   // entry will (eventually) disappear
```

## 6. IdentityHashMap
* Compares keys with **`==`** (reference equality) and `System.identityHashCode`, not `equals/hashCode`.
* Uses linear probing (open addressing), not chaining.
* Use for: object graph traversal (serialization, deep copy — "have I visited this exact object?").
```java
Map<String, Integer> m = new IdentityHashMap<>();
m.put(new String("a"), 1); m.put(new String("a"), 2);
m.size();   // 2 — two distinct objects
```

## 7. Map Summary Table
| Map | Order | Null key | get | Thread-safe | Best for |
|-----|-------|----------|-----|-------------|---------|
| HashMap | none | ✅ | O(1) | ❌ | default |
| LinkedHashMap | insertion/access | ✅ | O(1) | ❌ | ordered output, LRU caches |
| TreeMap | sorted | ❌ | O(log n) | ❌ | range/nearest queries |
| Hashtable | none | ❌ | O(1) | ✅ | legacy only |
| ConcurrentHashMap | none | ❌ | O(1) | ✅ | concurrency |
| ConcurrentSkipListMap | sorted | ❌ | O(log n) | ✅ | concurrent sorted |
| EnumMap | enum order | ❌ | O(1) | ❌ | enum keys |
| WeakHashMap | none | ✅ | O(1) | ❌ | GC-friendly caches |
| IdentityHashMap | none | ✅ | O(1) | ❌ | reference identity |

▶️ Code: [`src/demos/OtherMapsDemo.java`](../src/main/java/com/javaprep/collections/demos/OtherMapsDemo.java), [`src/solutions/LRUCache.java`](../src/main/java/com/javaprep/collections/solutions/LRUCache.java)
➡️ Next: [09 — Iterators](09-Iterators-FailFast-FailSafe.md)

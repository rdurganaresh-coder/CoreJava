# 09 — Iterator, ListIterator, Spliterator, Fail-Fast vs Fail-Safe

## 1. Iterator<E>
| Method | Description |
|--------|-------------|
| `boolean hasNext()` | more elements? |
| `E next()` | returns next element; `NoSuchElementException` at end |
| `void remove()` | removes the element last returned by `next()` — once per `next()`, else `IllegalStateException` |
| `void forEachRemaining(Consumer)` | Java 8 |

```
list: [A, B, C]
cursor:  ^            hasNext()=true
next() → A    [A, B, C]
                 ^
next() → B    [A, B, C]
                    ^
remove() → removes B → [A, C], cursor adjusted
```

## 2. ListIterator<E> (List only, bidirectional)
| Method | Description |
|--------|-------------|
| `hasNext()`, `next()`, `nextIndex()` | forward |
| `hasPrevious()`, `previous()`, `previousIndex()` | backward |
| `remove()` | remove last returned |
| `set(E e)` | replace last returned |
| `add(E e)` | insert before cursor |

```java
List<String> l = new ArrayList<>(List.of("a", "b", "c"));
ListIterator<String> it = l.listIterator();
while (it.hasNext()) {
    String s = it.next();
    if (s.equals("b")) { it.set("B"); it.add("b2"); }
}
// [a, B, b2, c]
while (it.hasPrevious()) System.out.print(it.previous());  // c b2 B a
```

## 3. Iterator vs ListIterator vs Enumeration
| | Enumeration | Iterator | ListIterator |
|--|--|--|--|
| Applies to | Vector, Hashtable | all collections | Lists |
| Direction | forward | forward | both |
| Remove | ❌ | ✅ | ✅ |
| Add / Set | ❌ | ❌ | ✅ |
| Index info | ❌ | ❌ | ✅ |

## 4. Fail-Fast iterators
Most `java.util` collections (`ArrayList`, `HashMap`, `HashSet` …) keep a counter **`modCount`** incremented on every **structural** modification (add/remove, not `set`).

```mermaid
sequenceDiagram
    participant L as ArrayList (modCount=3)
    participant I as Iterator (expectedModCount=3)
    I->>L: next() ✔ (3 == 3)
    Note over L: list.add("X") → modCount = 4
    I->>L: next()
    L-->>I: modCount 4 ≠ expected 3 → ConcurrentModificationException
```

```java
List<Integer> nums = new ArrayList<>(List.of(1, 2, 3, 4));
for (Integer n : nums)
    if (n == 2) nums.remove(n);     // 💥 ConcurrentModificationException
```
✅ Fixes:
```java
nums.removeIf(n -> n == 2);                          // best
Iterator<Integer> it = nums.iterator();
while (it.hasNext()) if (it.next() == 2) it.remove(); // iterator's own remove keeps counts in sync
for (int i = nums.size() - 1; i >= 0; i--) if (nums.get(i) == 2) nums.remove(i); // backward index loop
```
> Fail-fast is **best effort**, not a guarantee — never rely on it for correctness in threads.
> Fun edge case: removing the **second-to-last** element in a for-each does NOT throw (loop ends because `hasNext()` checks `cursor != size`).

## 5. Fail-Safe (weakly consistent / snapshot) iterators
Concurrent collections (`java.util.concurrent`) never throw CME.

| Type | Collections | Behaviour |
|------|-------------|-----------|
| **Snapshot** | `CopyOnWriteArrayList`, `CopyOnWriteArraySet` | Iterates over a copy of the array taken at creation; won't see later changes; `iterator.remove()` unsupported |
| **Weakly consistent** | `ConcurrentHashMap`, `ConcurrentLinkedQueue`, `ConcurrentSkipListMap` | Traverses live structure; may or may not reflect concurrent changes; never throws CME |

| | Fail-Fast | Fail-Safe |
|--|--|--|
| Throws CME | ✅ | ❌ |
| Works on | original collection | copy / live concurrent structure |
| Memory overhead | none | possible (copy) |
| Examples | ArrayList, HashMap | CopyOnWriteArrayList, ConcurrentHashMap |

## 6. Spliterator (Java 8)
"Splittable iterator" used by parallel streams.
| Method | Description |
|--------|-------------|
| `tryAdvance(Consumer)` | process one element, `false` if none |
| `forEachRemaining(Consumer)` | |
| `trySplit()` | split off ~half into a new Spliterator |
| `estimateSize()` | |
| `characteristics()` | `ORDERED, DISTINCT, SORTED, SIZED, NONNULL, IMMUTABLE, CONCURRENT, SUBSIZED` |

## 7. Writing your own Iterable
```java
class Range implements Iterable<Integer> {
    private final int from, to;
    Range(int from, int to) { this.from = from; this.to = to; }
    public Iterator<Integer> iterator() {
        return new Iterator<>() {
            int cur = from;
            public boolean hasNext() { return cur < to; }
            public Integer next() {
                if (!hasNext()) throw new NoSuchElementException();
                return cur++;
            }
        };
    }
}
for (int i : new Range(1, 4)) System.out.print(i);   // 123
```

▶️ Code: [`src/demos/IteratorDemo.java`](../src/main/java/com/javaprep/collections/demos/IteratorDemo.java)
➡️ Next: [10 — Comparable vs Comparator](10-Comparable-vs-Comparator.md)

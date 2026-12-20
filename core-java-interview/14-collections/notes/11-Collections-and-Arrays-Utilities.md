# 11 — `java.util.Collections` & `java.util.Arrays` Utility Classes

> `Collection` (interface) ≠ `Collections` (utility class of static methods).

## 1. `Collections` — every important static method

### Sorting & ordering
| Method | Description |
|--------|-------------|
| `sort(List<T>)` | natural order, stable (TimSort), O(n log n) |
| `sort(List<T>, Comparator)` | custom |
| `reverse(List)` | reverse in place |
| `shuffle(List)` / `shuffle(List, Random)` | random permutation |
| `swap(List, i, j)` | swap two positions |
| `rotate(List, distance)` | `[1,2,3,4,5]` rotate 2 → `[4,5,1,2,3]` |
| `reverseOrder()` / `reverseOrder(Comparator)` | reversed comparator |

### Searching
| Method | Description |
|--------|-------------|
| `binarySearch(List, key)` | list **must be sorted**; returns index or `-(insertionPoint) - 1` |
| `binarySearch(List, key, Comparator)` | |
| `min(Collection)` / `max(Collection)` | natural |
| `min(Collection, Comparator)` / `max(..., Comparator)` | |
| `frequency(Collection, Object)` | count occurrences |
| `indexOfSubList(source, target)` / `lastIndexOfSubList` | |
| `disjoint(c1, c2)` | `true` if no common elements |

### Modifying
| Method | Description |
|--------|-------------|
| `addAll(Collection, T...)` | `Collections.addAll(list, "a", "b")` |
| `fill(List, obj)` | replace every element |
| `copy(dest, src)` | dest must be at least as long |
| `replaceAll(List, old, new)` | |
| `nCopies(n, obj)` | immutable list of n copies |

### Wrappers — unmodifiable (read-only **views**)
`unmodifiableCollection`, `unmodifiableList`, `unmodifiableSet`, `unmodifiableSortedSet`, `unmodifiableNavigableSet`, `unmodifiableMap`, `unmodifiableSortedMap`, `unmodifiableNavigableMap`, `unmodifiableSequencedCollection/Set/Map` (21).
```java
List<String> base = new ArrayList<>(List.of("a"));
List<String> ro = Collections.unmodifiableList(base);
// ro.add("b");  → UnsupportedOperationException
base.add("b");   // ro now shows [a, b] — it's a VIEW, not a copy
```

### Wrappers — synchronized
`synchronizedCollection`, `synchronizedList`, `synchronizedSet`, `synchronizedSortedSet`, `synchronizedNavigableSet`, `synchronizedMap`, `synchronizedSortedMap`, `synchronizedNavigableMap`.
```java
List<Integer> sync = Collections.synchronizedList(new ArrayList<>());
synchronized (sync) {                 // ⚠️ must lock manually while iterating
    for (Integer i : sync) { ... }
}
```

### Wrappers — checked (runtime type safety)
`checkedList(list, String.class)`, `checkedSet`, `checkedMap`, `checkedQueue`, … — catches heap pollution from raw types immediately.

### Empty / singleton (immutable)
`emptyList()`, `emptySet()`, `emptyMap()`, `emptyIterator()`, `emptySortedSet()`, `emptyNavigableMap()`…,
`singletonList(o)`, `singleton(o)`, `singletonMap(k, v)`.

### Other
| Method | Description |
|--------|-------------|
| `list(Enumeration)` | Enumeration → ArrayList |
| `enumeration(Collection)` | Collection → Enumeration |
| `newSetFromMap(Map<E,Boolean>)` | e.g. a concurrent set |
| `asLifoQueue(Deque)` | Deque as LIFO Queue view |

```java
List<Integer> nums = new ArrayList<>(List.of(5, 3, 9, 1, 3));
Collections.sort(nums);                         // [1, 3, 3, 5, 9]
Collections.binarySearch(nums, 5);              // 3
Collections.binarySearch(nums, 4);              // -4  (insertion point 3)
Collections.frequency(nums, 3);                 // 2
Collections.max(nums);                          // 9
Collections.reverse(nums);                      // [9, 5, 3, 3, 1]
Collections.rotate(nums, 1);                    // [1, 9, 5, 3, 3]
Collections.disjoint(nums, List.of(7, 8));      // true
```

---

## 2. `Arrays` — every important static method
| Method | Description |
|--------|-------------|
| `asList(T...)` | fixed-size List **backed by the array** |
| `sort(arr)` / `sort(arr, from, to)` / `sort(T[], Comparator)` | primitives: Dual-Pivot Quicksort; objects: TimSort |
| `parallelSort(arr)` | fork/join for large arrays |
| `binarySearch(arr, key)` | sorted array required |
| `equals(a, b)` / `deepEquals(a, b)` | element-wise / nested arrays |
| `hashCode(a)` / `deepHashCode(a)` | |
| `toString(a)` / `deepToString(a)` | `[1, 2, 3]` / `[[1, 2], [3]]` |
| `fill(arr, val)` / `setAll(arr, i -> ...)` | |
| `copyOf(arr, newLen)` / `copyOfRange(arr, from, to)` | |
| `stream(arr)` | `IntStream`/`Stream<T>` |
| `compare(a, b)` / `mismatch(a, b)` | Java 9 lexicographic compare / first differing index |
| `parallelPrefix(arr, op)` | cumulative operation |
| `spliterator(arr)` | |

```java
int[] a = {5, 2, 8, 1};
Arrays.sort(a);                              // [1, 2, 5, 8]
Arrays.binarySearch(a, 5);                   // 2
int[] b = Arrays.copyOf(a, 6);               // [1, 2, 5, 8, 0, 0]
Arrays.fill(b, 4, 6, 9);                     // [1, 2, 5, 8, 9, 9]
System.out.println(Arrays.toString(b));
Integer[] boxed = {3, 1, 2};
Arrays.sort(boxed, Collections.reverseOrder()); // [3, 2, 1]  (reverse needs object array)

List<String> fixed = Arrays.asList("x", "y");
fixed.set(0, "z");   // ok
// fixed.add("w");   // UnsupportedOperationException
```

⚠️ `Arrays.asList(int[])` gives `List<int[]>` of size 1 — use `Arrays.stream(arr).boxed().toList()`.

▶️ Code: [`src/demos/CollectionsUtilityDemo.java`](../src/main/java/com/javaprep/collections/demos/CollectionsUtilityDemo.java)
➡️ Next: [12 — Concurrent Collections](12-Concurrent-Collections.md)

# 02 — ArrayList (In Depth)

```java
public class ArrayList<E> extends AbstractList<E>
        implements List<E>, RandomAccess, Cloneable, java.io.Serializable
```

## 1. What it is
A **resizable array** implementation of `List`. Maintains insertion order, allows duplicates and `null`,
gives **O(1) random access** by index. **Not synchronized.**

## 2. Internal Working

```java
transient Object[] elementData;   // the backing array
private int size;                 // number of elements actually used
private static final int DEFAULT_CAPACITY = 10;
```

### Memory picture
```
size = 4, capacity = 10
 index:   0     1     2     3     4    5    6    7    8    9
       ┌─────┬─────┬─────┬─────┬────┬────┬────┬────┬────┬────┐
       │ "A" │ "B" │ "C" │ "D" │null│null│null│null│null│null│
       └─────┴─────┴─────┴─────┴────┴────┴────┴────┴────┴────┘
                               ▲ size
```

### Growth (resize) algorithm
1. `new ArrayList<>()` → backing array is an **empty shared array** (lazy). Capacity becomes **10** on the first `add`.
2. When `size == elementData.length`, `grow()` is called:
   `newCapacity = oldCapacity + (oldCapacity >> 1)` → **1.5×**
3. `Arrays.copyOf()` copies the old array into the new one → **O(n)** for that one add, but **amortized O(1)**.

```mermaid
flowchart LR
    A["add(e)"] --> B{size == capacity?}
    B -- No --> C["elementData[size++] = e"]
    B -- Yes --> D["newCap = old + old/2"] --> E["Arrays.copyOf(elementData, newCap)"] --> C
```
Capacity sequence: `10 → 15 → 22 → 33 → 49 → 73 → 109 …`

### Insert in the middle — `add(1, "X")`
```
Before: [A][B][C][D][ ]
          shift right ──►  System.arraycopy(elementData, 1, elementData, 2, size-1)
After:  [A][X][B][C][D]          → O(n)
```

### Remove from the middle — `remove(1)`
```
Before: [A][X][B][C][D]
          ◄── shift left
After:  [A][B][C][D][null]   ← last slot nulled so GC can reclaim it
```

## 3. Constructors

| Constructor | Description |
|-------------|-------------|
| `ArrayList()` | Empty; capacity 10 on first add |
| `ArrayList(int initialCapacity)` | Pre-sized — avoids resizes when you know the size |
| `ArrayList(Collection<? extends E> c)` | Copy of another collection |

## 4. Complete Method Reference

### Adding
| Method | Returns | Time | Example |
|--------|---------|------|---------|
| `add(E e)` | `boolean` (always true) | O(1)* | `list.add("A")` |
| `add(int index, E e)` | `void` | O(n) | `list.add(0, "First")` |
| `addAll(Collection c)` | `boolean` | O(m) | `list.addAll(List.of("X","Y"))` |
| `addAll(int index, Collection c)` | `boolean` | O(n+m) | `list.addAll(1, other)` |
| `addFirst(E)` / `addLast(E)` | `void` | O(n) / O(1) | Java 21 (SequencedCollection) |

### Accessing
| Method | Returns | Time | Notes |
|--------|---------|------|-------|
| `get(int index)` | `E` | O(1) | `IndexOutOfBoundsException` if invalid |
| `getFirst()` / `getLast()` | `E` | O(1) | Java 21; `NoSuchElementException` if empty |
| `indexOf(Object o)` | `int` | O(n) | First index or `-1` |
| `lastIndexOf(Object o)` | `int` | O(n) | Last index or `-1` |
| `contains(Object o)` | `boolean` | O(n) | `indexOf(o) >= 0` |
| `size()` / `isEmpty()` | | O(1) | |
| `subList(from, to)` | `List<E>` | O(1) | **View**, not copy; `to` exclusive |

### Updating
| Method | Returns | Time | Notes |
|--------|---------|------|-------|
| `set(int index, E e)` | old `E` | O(1) | Replaces |
| `replaceAll(UnaryOperator<E> op)` | `void` | O(n) | `list.replaceAll(String::toUpperCase)` |
| `sort(Comparator<? super E> c)` | `void` | O(n log n) | `null` → natural order (TimSort) |

### Removing
| Method | Returns | Time | Notes |
|--------|---------|------|-------|
| `remove(int index)` | removed `E` | O(n) | ⚠️ `remove(1)` on `List<Integer>` removes **index** 1 |
| `remove(Object o)` | `boolean` | O(n) | Use `remove(Integer.valueOf(1))` for value |
| `removeFirst()` / `removeLast()` | `E` | O(n)/O(1) | Java 21 |
| `removeAll(Collection c)` | `boolean` | O(n·m) | |
| `retainAll(Collection c)` | `boolean` | O(n·m) | |
| `removeIf(Predicate p)` | `boolean` | O(n) | Safest way to remove while "iterating" |
| `clear()` | `void` | O(n) | Nulls all slots, capacity unchanged |

### Capacity management
| Method | Description |
|--------|-------------|
| `ensureCapacity(int min)` | Grow once ahead of bulk insert |
| `trimToSize()` | Shrink capacity to `size` — frees memory |

### Iteration & conversion
| Method | Description |
|--------|-------------|
| `iterator()` | Fail-fast `Iterator` |
| `listIterator()` / `listIterator(int)` | Bidirectional, supports `add/set` |
| `forEach(Consumer)` | Lambda iteration |
| `spliterator()` | For parallel streams |
| `stream()` | Java 8 streams |
| `toArray()` / `toArray(T[])` / `toArray(IntFunction)` | Convert to array |
| `reversed()` | Java 21 — reverse-ordered **view** |
| `clone()` | Shallow copy |
| `equals()` / `hashCode()` / `toString()` | Element-wise |

## 5. Examples

```java
List<String> list = new ArrayList<>();
list.add("Java"); list.add("Python"); list.add("C");
list.add(1, "Go");                    // [Java, Go, Python, C]
list.set(3, "C++");                   // [Java, Go, Python, C++]
list.remove("Go");                    // [Java, Python, C++]
System.out.println(list.get(0));      // Java
System.out.println(list.indexOf("C++")); // 2
list.sort(Comparator.naturalOrder()); // [C++, Java, Python]
list.replaceAll(String::toUpperCase); // [C++, JAVA, PYTHON]
list.removeIf(s -> s.startsWith("C"));// [JAVA, PYTHON]

// The remove(int) vs remove(Object) trap
List<Integer> nums = new ArrayList<>(List.of(10, 20, 30));
nums.remove(1);                       // removes index 1 → [10, 30]
nums.remove(Integer.valueOf(10));     // removes value 10 → [30]
```

### subList is a VIEW
```java
List<Integer> base = new ArrayList<>(List.of(1,2,3,4,5));
List<Integer> view = base.subList(1, 4);   // [2,3,4]
view.clear();                               // base → [1,5]
// Structural change to base after creating view → ConcurrentModificationException on view
```

### Arrays.asList vs ArrayList vs List.of
| | `new ArrayList<>(..)` | `Arrays.asList(..)` | `List.of(..)` |
|--|--|--|--|
| add/remove | ✅ | ❌ (fixed size) | ❌ |
| set | ✅ | ✅ (writes through to array) | ❌ |
| null | ✅ | ✅ | ❌ NPE |

## 6. Iterating — 6 ways
```java
for (int i = 0; i < list.size(); i++) list.get(i);   // 1. index (fast: RandomAccess)
for (String s : list) {}                              // 2. for-each
Iterator<String> it = list.iterator();                // 3. iterator (safe remove)
while (it.hasNext()) if (it.next().isEmpty()) it.remove();
ListIterator<String> li = list.listIterator(list.size()); // 4. backwards
while (li.hasPrevious()) li.previous();
list.forEach(System.out::println);                    // 5. forEach
list.stream().filter(s -> s.length() > 2).toList();   // 6. stream
```

## 7. Pitfalls
* Removing inside a for-each → **`ConcurrentModificationException`** (use `iterator.remove()` or `removeIf`).
* `remove(int)` vs `remove(Object)` with `Integer`.
* Not thread-safe → use `Collections.synchronizedList()` or `CopyOnWriteArrayList`.
* `contains` is O(n) — if you call it in a loop, use a `HashSet` instead.
* Pre-size with `new ArrayList<>(n)` for big known sizes.

## 8. When to use
✅ Reads/iteration dominate, index access, append at end — **the default List choice (95% of cases).**
❌ Frequent inserts/removes at the front → `ArrayDeque`.

▶️ Code: [`src/demos/ArrayListDemo.java`](../src/main/java/com/javaprep/collections/demos/ArrayListDemo.java)
➡️ Next: [03 — LinkedList](03-LinkedList.md)

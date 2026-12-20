# 01 — Java Collections Framework: Overview & Hierarchy

## 1. What is the Collections Framework?

A **collection** is an object that groups multiple elements into a single unit.
The **Java Collections Framework (JCF)**, introduced in Java 1.2 (`java.util`), is a unified architecture of:

| Part | Meaning | Examples |
|------|---------|----------|
| **Interfaces** | Abstract data types (the *contract*) | `List`, `Set`, `Queue`, `Deque`, `Map` |
| **Implementations** | Concrete data structures | `ArrayList`, `HashSet`, `HashMap`, `TreeMap` |
| **Algorithms** | Reusable static methods | `Collections.sort()`, `binarySearch()`, `shuffle()` |

### Why it exists (problems with arrays)
| Arrays | Collections |
|--------|-------------|
| Fixed size | Grow / shrink dynamically |
| Hold primitives and objects | Hold objects only (primitives are auto-boxed: `int` → `Integer`) |
| No built-in algorithms | Rich API: search, sort, filter, streams |
| Type-safe at runtime only | Generics give compile-time type safety |

---

## 2. Complete Hierarchy

```mermaid
classDiagram
    direction TB
    class Iterable~T~ {
        <<interface>>
        +iterator() Iterator~T~
        +forEach(Consumer)
        +spliterator()
    }
    class Collection~E~ {
        <<interface>>
    }
    class SequencedCollection~E~ {
        <<interface Java21>>
    }
    class List~E~ { <<interface>> }
    class Set~E~ { <<interface>> }
    class Queue~E~ { <<interface>> }
    class Deque~E~ { <<interface>> }
    class SortedSet~E~ { <<interface>> }
    class NavigableSet~E~ { <<interface>> }

    Iterable <|-- Collection
    Collection <|-- SequencedCollection
    Collection <|-- Set
    Collection <|-- Queue
    SequencedCollection <|-- List
    SequencedCollection <|-- Deque
    Queue <|-- Deque
    Set <|-- SortedSet
    SortedSet <|-- NavigableSet

    List <|.. ArrayList
    List <|.. LinkedList
    List <|.. Vector
    Vector <|-- Stack
    Deque <|.. LinkedList
    Deque <|.. ArrayDeque
    Queue <|.. PriorityQueue
    Set <|.. HashSet
    HashSet <|-- LinkedHashSet
    NavigableSet <|.. TreeSet
```

### Map hierarchy (separate tree)

```mermaid
classDiagram
    class Map~K,V~ { <<interface>> }
    class SequencedMap~K,V~ { <<interface Java21>> }
    class SortedMap~K,V~ { <<interface>> }
    class NavigableMap~K,V~ { <<interface>> }
    class ConcurrentMap~K,V~ { <<interface>> }

    Map <|-- SequencedMap
    SequencedMap <|-- SortedMap
    SortedMap <|-- NavigableMap
    Map <|-- ConcurrentMap

    Map <|.. HashMap
    HashMap <|-- LinkedHashMap
    Map <|.. Hashtable
    Hashtable <|-- Properties
    NavigableMap <|.. TreeMap
    Map <|.. EnumMap
    Map <|.. WeakHashMap
    Map <|.. IdentityHashMap
    ConcurrentMap <|.. ConcurrentHashMap
```

### ASCII version (for quick revision)

```
                         Iterable
                            │
                        Collection
          ┌─────────────────┼──────────────────┐
         List              Set               Queue
   ┌──────┼───────┐    ┌────┴─────┐       ┌────┴────────┐
ArrayList │    Vector HashSet  SortedSet PriorityQueue Deque
      LinkedList  │      │        │                  ┌──┴───────┐
                Stack LinkedHashSet NavigableSet  ArrayDeque LinkedList
                                    │
                                 TreeSet

   Map (not a Collection)
   ├── HashMap ── LinkedHashMap
   ├── Hashtable ── Properties
   ├── SortedMap ── NavigableMap ── TreeMap
   ├── EnumMap, WeakHashMap, IdentityHashMap
   └── ConcurrentMap ── ConcurrentHashMap, ConcurrentSkipListMap
```

---

## 3. `Iterable<T>` interface — the root

| Method | Description |
|--------|-------------|
| `Iterator<T> iterator()` | Returns an iterator — enables the **for-each** loop |
| `default void forEach(Consumer<? super T> action)` | Performs action on each element (Java 8) |
| `default Spliterator<T> spliterator()` | Splittable iterator for parallel streams (Java 8) |

```java
List<String> list = List.of("a", "b", "c");
for (String s : list) System.out.println(s);   // uses iterator()
list.forEach(System.out::println);             // uses forEach()
```

---

## 4. `Collection<E>` interface — methods every collection has

| Category | Method | Returns | Description |
|----------|--------|---------|-------------|
| Add | `add(E e)` | `boolean` | Adds element; `false` if collection unchanged (e.g. Set duplicate) |
| Add | `addAll(Collection<? extends E> c)` | `boolean` | Adds all elements of `c` |
| Remove | `remove(Object o)` | `boolean` | Removes one occurrence |
| Remove | `removeAll(Collection<?> c)` | `boolean` | Removes all elements also in `c` (set difference) |
| Remove | `retainAll(Collection<?> c)` | `boolean` | Keeps only elements also in `c` (intersection) |
| Remove | `removeIf(Predicate<? super E> p)` | `boolean` | Removes all matching elements (Java 8) |
| Remove | `clear()` | `void` | Removes everything |
| Query | `size()` | `int` | Number of elements |
| Query | `isEmpty()` | `boolean` | `size() == 0` |
| Query | `contains(Object o)` | `boolean` | Uses `equals()` |
| Query | `containsAll(Collection<?> c)` | `boolean` | Subset test |
| Convert | `toArray()` | `Object[]` | Copy into new array |
| Convert | `toArray(T[] a)` | `T[]` | Typed array |
| Convert | `toArray(IntFunction<T[]> gen)` | `T[]` | `list.toArray(String[]::new)` (Java 11) |
| Iterate | `iterator()` | `Iterator<E>` | |
| Stream | `stream()` / `parallelStream()` | `Stream<E>` | Java 8 |
| Object | `equals(Object)` / `hashCode()` | | Contract defined by List/Set |

```java
Collection<Integer> c = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6));
c.removeIf(n -> n % 2 == 0);              // [1, 3, 5]
c.retainAll(List.of(1, 5, 9));            // [1, 5]
Integer[] arr = c.toArray(Integer[]::new);
```

> **Optional operations**: some methods (like `add` on `List.of(...)`) throw
> `UnsupportedOperationException`. The interface allows implementations to refuse modification.

---

## 5. Core interfaces at a glance

| Interface | Duplicates | Order | Null | Key idea |
|-----------|-----------|-------|------|----------|
| `List` | ✅ | Insertion (index-based) | ✅ | Ordered sequence, positional access |
| `Set` | ❌ | Depends on impl | Depends | Mathematical set, uniqueness via `equals/hashCode` or `compareTo` |
| `SortedSet/NavigableSet` | ❌ | Sorted | ❌ (TreeSet) | Range queries: `floor`, `ceiling`, `headSet` |
| `Queue` | ✅ | FIFO / priority | Mostly ❌ | `offer/poll/peek` |
| `Deque` | ✅ | Both ends | ❌ (ArrayDeque) | Stack + Queue |
| `Map` | Keys ❌, values ✅ | Depends | Depends | Key → value lookup |

---

## 6. Implementations Comparison (most-asked table)

| Class | Data Structure | Ordered? | Sorted? | Null allowed | Thread-safe | get / contains | add | remove |
|-------|---------------|----------|---------|--------------|-------------|----------------|-----|--------|
| `ArrayList` | Dynamic array | ✅ | ❌ | ✅ | ❌ | O(1) index / O(n) search | O(1) amortized | O(n) |
| `LinkedList` | Doubly linked list | ✅ | ❌ | ✅ | ❌ | O(n) | O(1) at ends | O(1) at ends / via iterator |
| `Vector` | Dynamic array | ✅ | ❌ | ✅ | ✅ (synchronized) | O(1) | O(1) amortized | O(n) |
| `HashSet` | HashMap backed | ❌ | ❌ | one null | ❌ | O(1) avg | O(1) | O(1) |
| `LinkedHashSet` | Hash + linked list | ✅ insertion | ❌ | one null | ❌ | O(1) | O(1) | O(1) |
| `TreeSet` | Red-Black tree | ✅ | ✅ | ❌ | ❌ | O(log n) | O(log n) | O(log n) |
| `PriorityQueue` | Binary heap | heap | partial | ❌ | ❌ | peek O(1) | O(log n) | poll O(log n) |
| `ArrayDeque` | Circular array | ✅ | ❌ | ❌ | ❌ | ends O(1) | O(1) | O(1) at ends |
| `HashMap` | Array of buckets (list/tree) | ❌ | ❌ | 1 null key | ❌ | O(1) avg | O(1) | O(1) |
| `LinkedHashMap` | HashMap + doubly linked | ✅ | ❌ | 1 null key | ❌ | O(1) | O(1) | O(1) |
| `TreeMap` | Red-Black tree | ✅ | ✅ by key | ❌ null key | ❌ | O(log n) | O(log n) | O(log n) |
| `Hashtable` | Hash buckets | ❌ | ❌ | ❌ | ✅ | O(1) | O(1) | O(1) |
| `ConcurrentHashMap` | Buckets + CAS | ❌ | ❌ | ❌ | ✅ | O(1) | O(1) | O(1) |

---

## 7. Generics in Collections (quick recap)

```java
List<String> names = new ArrayList<>();   // diamond operator (Java 7)
names.add("Ravi");
// names.add(10);  // compile error — type safety

// Wildcards — PECS: Producer Extends, Consumer Super
double sum(Collection<? extends Number> nums) { ... }   // read from it
void fill(List<? super Integer> sink) { sink.add(1); }  // write to it
```

## 8. `equals()` and `hashCode()` — why they matter

* `contains`, `remove`, `indexOf` use **`equals()`**.
* `HashSet` / `HashMap` use **`hashCode()` first, then `equals()`**.
* **Contract**: if `a.equals(b)` then `a.hashCode() == b.hashCode()`. Breaking it makes objects "disappear" in hash collections.
* `TreeSet` / `TreeMap` use **`compareTo()`/`compare()`** instead — two elements with `compare == 0` are treated as duplicates.

```java
record Point(int x, int y) {}   // records auto-generate equals/hashCode — perfect keys
```

➡️ Next: [02 — ArrayList](02-ArrayList.md)

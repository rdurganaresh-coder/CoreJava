# 13 — Immutable Collections (Java 9+) & Sequenced Collections (Java 21)

## 1. Unmodifiable vs Immutable
| | Unmodifiable view | Immutable collection |
|--|--|--|
| Created by | `Collections.unmodifiableList(list)` | `List.of(...)`, `List.copyOf(...)`, `stream.toList()` |
| Can **you** modify through it? | ❌ | ❌ |
| Can the **backing** collection change it? | ✅ (changes show through) | ❌ no backing collection |
| Nulls | allowed | ❌ `NullPointerException` |

```java
List<String> src = new ArrayList<>(List.of("a"));
List<String> view = Collections.unmodifiableList(src);
List<String> copy = List.copyOf(src);
src.add("b");
System.out.println(view);  // [a, b]
System.out.println(copy);  // [a]
```

## 2. Factory methods
| Method | Notes |
|--------|-------|
| `List.of(e1, …)` | overloads 0–10 + varargs |
| `Set.of(e1, …)` | duplicates → `IllegalArgumentException`; iteration order **randomized per JVM run** |
| `Map.of(k1, v1, … k10, v10)` | max 10 pairs |
| `Map.ofEntries(Map.entry(k, v), …)` | unlimited |
| `List.copyOf / Set.copyOf / Map.copyOf` | returns same instance if already immutable |
| `Stream.toList()` (16) | unmodifiable list |
| `Collectors.toUnmodifiableList/Set/Map()` (10) | |

All of them: no nulls, `add/remove/set/clear` → `UnsupportedOperationException`, thread-safe to share, memory-efficient (special classes `List12`, `ListN`, `SetN`, `MapN`).

> Immutability is **shallow**: `List.of(new StringBuilder("x"))` — the builder itself can still change.

## 3. Sequenced Collections (Java 21, JEP 431)
Before Java 21 there was no common way to get "first/last element" — `list.get(0)`, `deque.getFirst()`, `sortedSet.first()`, `linkedHashSet.iterator().next()`… Java 21 added three interfaces:

```mermaid
graph TD
    Collection --> SequencedCollection
    SequencedCollection --> List
    SequencedCollection --> Deque
    SequencedCollection --> SequencedSet
    Set --> SequencedSet
    SequencedSet --> SortedSet
    SequencedSet --> LinkedHashSet
    Map --> SequencedMap
    SequencedMap --> SortedMap
    SequencedMap --> LinkedHashMap
```

### SequencedCollection<E>
| Method | Description |
|--------|-------------|
| `addFirst(E)` / `addLast(E)` | (unsupported on SortedSet) |
| `getFirst()` / `getLast()` | `NoSuchElementException` if empty |
| `removeFirst()` / `removeLast()` | |
| `reversed()` | reverse-ordered **view** |

### SequencedSet<E>
Same, with `reversed()` returning `SequencedSet`. On `LinkedHashSet`, `addFirst` **moves** an existing element to the front.

### SequencedMap<K,V>
| Method | Description |
|--------|-------------|
| `firstEntry()` / `lastEntry()` | |
| `pollFirstEntry()` / `pollLastEntry()` | remove & return |
| `putFirst(k, v)` / `putLast(k, v)` | |
| `reversed()` | |
| `sequencedKeySet()` / `sequencedValues()` / `sequencedEntrySet()` | |

```java
List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
list.getFirst();          // 1
list.getLast();           // 3
list.reversed();          // [3, 2, 1] (view)
list.addFirst(0);         // [0, 1, 2, 3]

LinkedHashMap<String,Integer> m = new LinkedHashMap<>();
m.put("b", 2); m.put("c", 3);
m.putFirst("a", 1);       // {a=1, b=2, c=3}
m.lastEntry();            // c=3
m.pollFirstEntry();       // a=1 removed
```

▶️ Code: [`src/demos/ImmutableSequencedDemo.java`](../src/main/java/com/javaprep/collections/demos/ImmutableSequencedDemo.java)
➡️ Next: [14 — Streams with Collections](14-Streams-with-Collections.md)

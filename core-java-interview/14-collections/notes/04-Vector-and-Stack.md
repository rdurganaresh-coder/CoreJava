# 04 — Vector & Stack (Legacy Classes)

## 1. Vector
```java
public class Vector<E> extends AbstractList<E>
        implements List<E>, RandomAccess, Cloneable, Serializable
```
* Exists since **JDK 1.0** (before the Collections Framework), retrofitted to implement `List` in 1.2.
* Same idea as `ArrayList` (dynamic array), but **every public method is `synchronized`**.
* Grows by **2×** (or by `capacityIncrement` if given) instead of 1.5×.

```
Vector capacity growth (default): 10 → 20 → 40 → 80
ArrayList capacity growth:        10 → 15 → 22 → 33
```

### Constructors
| Constructor | Description |
|---|---|
| `Vector()` | capacity 10 |
| `Vector(int initialCapacity)` | |
| `Vector(int initialCapacity, int capacityIncrement)` | grows by fixed amount |
| `Vector(Collection c)` | |

### Vector-specific (legacy) methods
| Method | Modern equivalent |
|--------|-------------------|
| `addElement(E)` | `add(E)` |
| `insertElementAt(E, int)` | `add(int, E)` |
| `elementAt(int)` | `get(int)` |
| `setElementAt(E, int)` | `set(int, E)` |
| `removeElement(Object)` | `remove(Object)` |
| `removeElementAt(int)` | `remove(int)` |
| `removeAllElements()` | `clear()` |
| `firstElement()` / `lastElement()` | `getFirst()` / `getLast()` |
| `elements()` → `Enumeration<E>` | `iterator()` |
| `capacity()` | — (ArrayList doesn't expose capacity) |
| `setSize(int)` | pads with nulls / truncates |
| `copyInto(Object[])` | `toArray()` |
| `indexOf(Object, int from)` / `lastIndexOf(Object, int from)` | — |

Plus every `List` method (`add`, `get`, `set`, `remove`, `sort`, `subList`, …).

### Enumeration vs Iterator
| `Enumeration` (legacy) | `Iterator` |
|---|---|
| `hasMoreElements()`, `nextElement()` | `hasNext()`, `next()`, `remove()` |
| Read-only | Can remove |
| Not fail-fast (for Vector's `elements()`) | Fail-fast |
| Java 9: `asIterator()` | |

### Vector vs ArrayList
| | Vector | ArrayList |
|--|--------|-----------|
| Synchronized | ✅ every method | ❌ |
| Speed (single thread) | slower (lock overhead) | faster |
| Growth | 2× | 1.5× |
| Legacy methods | ✅ | ❌ |
| Recommended? | ❌ | ✅ (use `Collections.synchronizedList` / `CopyOnWriteArrayList` for threads) |

> ⚠️ Synchronizing individual methods doesn't make compound actions safe:
> `if (!v.contains(x)) v.add(x);` is still a race condition.

---

## 2. Stack
```java
public class Stack<E> extends Vector<E>
```
**LIFO** (Last-In-First-Out). Extends `Vector` → synchronized and also exposes index methods (a design flaw: you can `add(0, x)` into a "stack").

```
   push(30) ──►  ┌────┐  ◄── top  ── pop() returns 30
                 │ 30 │
                 ├────┤
                 │ 20 │
                 ├────┤
                 │ 10 │
                 └────┘
```

### Stack Methods
| Method | Returns | Description |
|--------|---------|-------------|
| `push(E item)` | `E` | Push onto top |
| `pop()` | `E` | Remove & return top — `EmptyStackException` if empty |
| `peek()` | `E` | Return top without removing — `EmptyStackException` if empty |
| `empty()` | `boolean` | `true` if empty (also `isEmpty()`) |
| `search(Object o)` | `int` | **1-based** distance from top; `-1` if absent |

```java
Stack<Integer> st = new Stack<>();
st.push(10); st.push(20); st.push(30);
st.peek();       // 30
st.search(10);   // 3   (top is position 1)
st.pop();        // 30
st.empty();      // false
System.out.println(st); // [10, 20]  ← printed bottom → top
```

### Why prefer `ArrayDeque` for stacks
```java
Deque<Integer> stack = new ArrayDeque<>();
stack.push(1); stack.push(2);
stack.pop();   // 2
stack.peek();  // 1
```
| | `Stack` | `ArrayDeque` |
|--|--|--|
| Synchronized overhead | yes | no |
| Leaks index methods | yes | no |
| Null allowed | yes | no |
| Javadoc recommendation | "use Deque instead" | ✅ |

▶️ Code: [`src/demos/VectorStackDemo.java`](../src/main/java/com/javaprep/collections/demos/VectorStackDemo.java)
➡️ Next: [05 — Sets](05-Set-HashSet-LinkedHashSet-TreeSet.md)

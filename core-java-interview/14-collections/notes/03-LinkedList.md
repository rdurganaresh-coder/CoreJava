# 03 — LinkedList (In Depth)

```java
public class LinkedList<E> extends AbstractSequentialList<E>
        implements List<E>, Deque<E>, Cloneable, java.io.Serializable
```

## 1. What it is
A **doubly linked list** implementing **both `List` and `Deque`**. So it works as a list, a queue, a stack and a deque.
Allows duplicates and `null`. Not synchronized. **No `RandomAccess`** — `get(i)` walks the nodes.

## 2. Internal Structure

```java
private static class Node<E> {
    E item;
    Node<E> next;
    Node<E> prev;
}
transient Node<E> first;
transient Node<E> last;
transient int size;
```

```
 first                                                    last
   │                                                        │
   ▼                                                        ▼
┌──────────────┐    ┌──────────────┐    ┌──────────────┐
│prev│ "A" │next│◄──►│prev│ "B" │next│◄──►│prev│ "C" │next│
│null│     │  ●─┼───►│ ●  │     │  ●─┼───►│ ●  │     │null│
└──────────────┘    └──────────────┘    └──────────────┘
```

### Insert in the middle (once you are at the node) — O(1)
```mermaid
flowchart LR
    A["A"] -->|next| X["X (new)"]
    X -->|next| B["B"]
    B -->|prev| X
    X -->|prev| A
```
Steps for `linkBefore(X, B)`: `X.prev = B.prev; X.next = B; B.prev.next = X; B.prev = X; size++`.

### `get(index)` optimisation
`node(index)` starts from **first** if `index < size/2`, otherwise from **last** → at most n/2 hops, still **O(n)**.

## 3. Constructors
| Constructor | Description |
|---|---|
| `LinkedList()` | Empty list |
| `LinkedList(Collection c)` | Copies `c` |

## 4. Complete Method Reference

### List methods (index-based — O(n) because of traversal)
| Method | Returns | Time |
|--------|---------|------|
| `add(E e)` | `boolean` | O(1) (appends to tail) |
| `add(int index, E e)` | `void` | O(n) |
| `addAll(Collection c)` / `addAll(int, Collection)` | `boolean` | O(m) / O(n+m) |
| `get(int index)` | `E` | O(n) |
| `set(int index, E e)` | old `E` | O(n) |
| `remove(int index)` | `E` | O(n) |
| `remove(Object o)` | `boolean` | O(n) |
| `indexOf(Object)` / `lastIndexOf(Object)` | `int` | O(n) |
| `contains(Object)` | `boolean` | O(n) |
| `size()`, `clear()`, `isEmpty()` | | O(1)/O(n)/O(1) |
| `listIterator(int)` | `ListIterator` | add/remove at cursor in **O(1)** |
| `toArray()`, `clone()`, `sort()`, `replaceAll()`, `removeIf()` | | |

### Deque methods — head operations (O(1))
| Throws exception | Returns special value | Meaning |
|------------------|----------------------|---------|
| `addFirst(e)` | `offerFirst(e)` → `boolean` | Insert at head |
| `removeFirst()` | `pollFirst()` → `null` if empty | Remove head |
| `getFirst()` | `peekFirst()` → `null` if empty | Look at head |

### Deque methods — tail operations (O(1))
| Throws exception | Returns special value | Meaning |
|------------------|----------------------|---------|
| `addLast(e)` | `offerLast(e)` | Insert at tail |
| `removeLast()` | `pollLast()` | Remove tail |
| `getLast()` | `peekLast()` | Look at tail |

### Queue methods (FIFO = tail in, head out)
| Method | Equivalent |
|--------|-----------|
| `offer(e)` / `add(e)` | `offerLast` / `addLast` |
| `poll()` / `remove()` | `pollFirst` / `removeFirst` |
| `peek()` / `element()` | `peekFirst` / `getFirst` |

### Stack methods (LIFO = head in, head out)
| Method | Equivalent |
|--------|-----------|
| `push(e)` | `addFirst(e)` |
| `pop()` | `removeFirst()` |
| `peek()` | `peekFirst()` |

### Other
| Method | Description |
|--------|-------------|
| `removeFirstOccurrence(Object)` | Removes first match scanning from head |
| `removeLastOccurrence(Object)` | Removes first match scanning from tail |
| `descendingIterator()` | Iterates tail → head |
| `reversed()` | Java 21 reverse view |

## 5. Examples
```java
LinkedList<String> ll = new LinkedList<>(List.of("B", "C"));
ll.addFirst("A");          // [A, B, C]
ll.addLast("D");           // [A, B, C, D]
ll.removeFirst();          // [B, C, D]
ll.peekLast();             // D
ll.push("Z");              // [Z, B, C, D]   (stack push = addFirst)
ll.pop();                  // Z
ll.offer("E");             // [B, C, D, E]   (queue offer = addLast)
ll.poll();                 // B

// Efficient middle insertion with ListIterator
ListIterator<String> it = ll.listIterator();
while (it.hasNext()) if (it.next().equals("C")) it.add("C2");  // O(1) per insert
```

## 6. ArrayList vs LinkedList

| Aspect | ArrayList | LinkedList |
|--------|-----------|-----------|
| Structure | Dynamic array | Doubly linked nodes |
| `get(i)` | **O(1)** | O(n) |
| Add at end | O(1) amortized | O(1) |
| Add at front | O(n) | **O(1)** |
| Add/remove in middle | O(n) shift | O(n) to find + O(1) to link |
| Memory per element | ~4–8 bytes ref | ~24+ bytes (item + 2 refs + object header) |
| CPU cache | Contiguous → cache-friendly | Scattered → cache misses |
| Implements | `List`, `RandomAccess` | `List`, `Deque` |
| Use as queue/stack | ❌ | ✅ (but `ArrayDeque` is faster) |

> **Real-world note:** Because of cache locality, `ArrayList` beats `LinkedList` in almost all benchmarks,
> even for many middle insertions. Use `LinkedList` mainly when you need a `List` **and** a `Deque`, or insert/remove
> through a `ListIterator` constantly.

## 7. Pitfalls
* `for (int i...) ll.get(i)` → **O(n²)**. Always iterate with for-each / iterator.
* `pop()`/`remove()` on empty → `NoSuchElementException`; `poll()` returns `null`.

▶️ Code: [`src/demos/LinkedListDemo.java`](../src/main/java/com/javaprep/collections/demos/LinkedListDemo.java)
➡️ Next: [04 — Vector & Stack](04-Vector-and-Stack.md)

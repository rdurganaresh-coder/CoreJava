# Java Collections Framework — Complete In-Depth Guide

A complete study pack for the Java Collections Framework (JCF): theory, internals, diagrams,
**every important method of every major class**, runnable Java demos, and solved practice problems.

Written for **Java 21** (covers Java 8 → 21 features: streams, `forEach`, `removeIf`,
`List.of`, `Map.ofEntries`, `SequencedCollection`, etc.).

> Diagrams use **Mermaid** (renders on GitHub, GitLab, VS Code with the "Markdown Preview Mermaid"
> extension, Obsidian, IntelliJ) plus plain-text ASCII diagrams for internals.

---

## 📚 Study Order

| # | File | What you learn |
|---|------|----------------|
| 01 | [Framework Overview & Hierarchy](notes/01-Overview-and-Hierarchy.md) | Why collections, full hierarchy diagram, `Iterable`, `Collection` interface methods, Big-O cheat sheet |
| 02 | [ArrayList](notes/02-ArrayList.md) | Internals (dynamic array, growth 1.5x), every method with examples |
| 03 | [LinkedList](notes/03-LinkedList.md) | Doubly linked nodes, List + Deque methods, ArrayList vs LinkedList |
| 04 | [Vector & Stack](notes/04-Vector-and-Stack.md) | Legacy synchronized lists, Stack methods, why `ArrayDeque` is preferred |
| 05 | [Set: HashSet, LinkedHashSet, TreeSet](notes/05-Set-HashSet-LinkedHashSet-TreeSet.md) | Hashing, uniqueness, `NavigableSet` methods, EnumSet |
| 06 | [Queue, Deque, PriorityQueue, ArrayDeque](notes/06-Queue-Deque-PriorityQueue-ArrayDeque.md) | FIFO/LIFO, binary heap internals, circular buffer |
| 07 | [HashMap Internals & Methods](notes/07-HashMap.md) | Buckets, hash spreading, collisions, treeification, resize, every Map method |
| 08 | [LinkedHashMap, TreeMap, Hashtable & others](notes/08-LinkedHashMap-TreeMap-Hashtable-Others.md) | Access order / LRU, Red-Black tree, `NavigableMap`, EnumMap, WeakHashMap, IdentityHashMap |
| 09 | [Iterator, ListIterator, Fail-Fast vs Fail-Safe](notes/09-Iterators-FailFast-FailSafe.md) | `modCount`, `ConcurrentModificationException`, Spliterator |
| 10 | [Comparable vs Comparator](notes/10-Comparable-vs-Comparator.md) | Natural ordering, comparator chaining, `equals` consistency |
| 11 | [Collections & Arrays Utility Classes](notes/11-Collections-and-Arrays-Utilities.md) | Every static method: sort, binarySearch, unmodifiable, synchronized, frequency… |
| 12 | [Concurrent Collections](notes/12-Concurrent-Collections.md) | ConcurrentHashMap, CopyOnWriteArrayList, BlockingQueue family, ConcurrentSkipListMap |
| 13 | [Immutable & Sequenced Collections (Java 9–21)](notes/13-Immutable-and-Sequenced-Collections.md) | `List.of`, `copyOf`, `SequencedCollection/Map`, unmodifiable vs immutable |
| 14 | [Streams with Collections](notes/14-Streams-with-Collections.md) | `Collectors` (groupingBy, partitioningBy, toMap…) |
| 15 | [Interview Questions & Practice Problems](notes/15-Interview-Questions-and-Practice.md) | 50 core Q&A, problem index linking to solutions |
| 16 | [Internal Working Deep Dive](notes/16-Internal-Working-Deep-Dive.md) | JDK-source-level: ArrayList grow, HashMap `putVal`/treeify/resize, LinkedHashMap hooks, TreeMap fix-ups, ConcurrentHashMap `sizeCtl`/CAS/transfer, memory footprint |
| 17 | [Custom Implementations](notes/17-Custom-Implementations.md) | Build ArrayList, LinkedList, HashMap, HashSet, ArrayDeque, PriorityQueue, TreeMap (red-black), ConcurrentHashMap, BlockingQueue, CopyOnWriteArrayList — all tested against the JDK |
| 18 | [Interview Questions — Complete](notes/18-Interview-Questions-Complete.md) | 46 verified "what's the output?" puzzles + 70 more Q&A (0–8 yrs) |
| 19 | [Senior / 10+ Years Interview Questions](notes/19-Senior-10-Plus-Years-Interview-Questions.md) | 74 deep questions: internals, JMM & concurrency, memory/GC, low-level design (rate limiter, order book, LRU/LFU, consistent hashing), production incidents, API design, treeification & Java 21–27 features |
| 20 | [Treeification Deep Dive](notes/20-Treeification-Deep-Dive.md) | List → red-black tree and back: the "9th node" rule, resize-instead-of-treeify, tree ordering (hash → compareTo → tieBreak), two-sided search, split/untreeify, TreeNode layout, ConcurrentHashMap `TreeBin` read/write lock |
| 21 | [Modern Java Collections: Java 8 → 27](notes/21-Modern-Java-Collections-8-to-27.md) | Every collections feature by version with internals: immutable factories (SALT, probing), `newHashMap`, Sequenced Collections, Stream Gatherers (JDK 24), lazy `List/Map/Set.ofLazy` (JDK 25–27), compact object headers, Valhalla |

## 💻 Java Code

```
src/main/java/com/javaprep/collections/
├── demos/        ← one runnable file per topic; every method demonstrated with printed output
│   ├── ArrayListDemo.java
│   ├── LinkedListDemo.java
│   ├── VectorStackDemo.java
│   ├── SetDemo.java
│   ├── QueueDequeDemo.java
│   ├── HashMapDemo.java
│   ├── OtherMapsDemo.java
│   ├── IteratorDemo.java
│   ├── ComparatorDemo.java
│   ├── CollectionsUtilityDemo.java
│   ├── ConcurrentDemo.java
│   ├── ImmutableSequencedDemo.java
│   └── StreamsCollectorsDemo.java
├── custom/       ← from-scratch implementations, each self-tested against the JDK class
│   ├── CustomHashMap.java        ← Java 8–21 HashMap: TREEIFY / untreeify / split, compute*, newHashMap
│   ├── MyLinkedHashMap.java      ← extends CustomHashMap via JDK hooks; LRU; Java 21 putFirst/putLast
│   ├── MyArrayList.java          ← 2 empty arrays, overflow-safe growth, bitmap removeIf, Java 21 reversed()
│   ├── MyLinkedList.java         MyHashSet.java          MyPriorityQueue.java
│   ├── MyArrayDeque.java         ← Java 6–8 power-of-two design
│   ├── MyArrayDequeModern.java   ← Java 9+ design (any capacity, inc/dec, +50% growth)
│   ├── MyTreeMap.java (red-black)
│   ├── MyConcurrentHashMap.java  ← CAS + bin locks, ForwardingNode cooperative RESIZE, TreeBin read/write lock
│   ├── MyImmutableCollections.java ← List12/ListN, SetN/MapN open addressing, SALT-randomised order
│   ├── MyGatherers.java          ← JDK 24 Stream Gatherers re-implemented (runs on 21), mapConcurrent on virtual threads
│   ├── MyLazyCollections.java    ← JDK 25–27 LazyConstant, List.ofLazy, Map.ofLazy, Set.ofLazy
│   ├── MyBlockingQueue.java      MyCopyOnWriteArrayList.java
│   └── MyStackAndQueue.java
├── interview/
│   └── TrickyOutputs.java        ← 46 "what's the output?" puzzles, run to verify
└── solutions/    ← classic collection-based problems, solved and explained
    ├── LRUCache.java
    ├── TopKFrequent.java
    ├── GroupAnagrams.java
    ├── TwoSum.java
    ├── ValidParentheses.java
    ├── SlidingWindowMax.java
    ├── MergeKSortedLists.java
    ├── FirstNonRepeatingChar.java
    ├── LongestConsecutiveSequence.java
    ├── MinStack.java
    ├── KthLargest.java
    ├── IntervalScheduling.java
    └── WordFrequencyCounter.java
```

### Run any file (Java 11+ single-file launch)

```bash
cd src/demos
java ArrayListDemo.java

cd ../solutions
java LRUCache.java

cd ../custom            # these depend on each other → compile the folder
javac *.java && java MyTreeMap
```

Or compile everything:

```bash
javac -d out src/demos/*.java src/solutions/*.java src/custom/*.java src/interview/*.java
java -cp out ArrayListDemo
```

---

## 🗺️ The Big Picture

```mermaid
graph TD
    Iterable --> Collection
    Collection --> List
    Collection --> Set
    Collection --> Queue
    List --> ArrayList
    List --> LinkedList
    List --> Vector
    Vector --> Stack
    Set --> HashSet
    HashSet --> LinkedHashSet
    Set --> SortedSet --> NavigableSet --> TreeSet
    Queue --> PriorityQueue
    Queue --> Deque
    Deque --> ArrayDeque
    Deque --> LinkedList

    Map --> HashMap
    HashMap --> LinkedHashMap
    Map --> Hashtable
    Map --> SortedMap --> NavigableMap --> TreeMap
```

> `Map` is part of the framework but does **not** extend `Collection`.

## ⚡ Choosing a Collection — Decision Flow

```mermaid
flowchart TD
    A[Need to store data] --> B{Key → Value pairs?}
    B -- Yes --> C{Need ordering?}
    C -- No --> HM[HashMap]
    C -- Insertion/access order --> LHM[LinkedHashMap]
    C -- Sorted by key --> TM[TreeMap]
    B -- No --> D{Duplicates allowed?}
    D -- No --> E{Ordering?}
    E -- None --> HS[HashSet]
    E -- Insertion --> LHS[LinkedHashSet]
    E -- Sorted --> TS[TreeSet]
    D -- Yes --> F{Access pattern?}
    F -- Index access / iterate --> AL[ArrayList]
    F -- FIFO / LIFO / both ends --> AD[ArrayDeque]
    F -- Priority / smallest first --> PQ[PriorityQueue]
    F -- Many inserts in middle via iterator --> LL[LinkedList]
```

## 📄 Sample Output
Every program's actual console output (Java 21) is saved in [`sample-output/`](sample-output/) so you can
compare your results.


⬅️ [All modules](../README.md)

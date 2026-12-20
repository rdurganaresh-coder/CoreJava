# 18 — Interview Questions: Tricky Outputs + 70 More Q&A (0–8 years)

> Chapter 15 has the 50 core questions. This chapter adds **46 "what's the output?" puzzles**, each verified by running [`src/interview/TrickyOutputs.java`](../src/main/java/com/javaprep/collections/interview/TrickyOutputs.java), plus **70 intermediate and advanced questions** with answers.
> For 10+ years / architect level, see [19 — Senior Interview Questions](19-Senior-10-Plus-Years-Interview-Questions.md).

---

## Part A — "What is the output?" (all verified on Java 21)

Try to answer each one before reading the output and explanation.

| # | Code | Output | Why |
|---|------|--------|-----|
| 1 | `List<Integer> l = new ArrayList<>(List.of(10,20,30)); l.remove(1);` | `[10, 30]` | `remove(int index)` wins over `remove(Object)` for an `int` literal |
| 2 | `Set<Short> s; for (short i=0;i<100;i++){ s.add(i); s.remove(i-1); }` → size | `100` | `i - 1` is an `int`, boxed to `Integer`; `Short(5).equals(Integer(5))` is false, so nothing is removed |
| 3 | `Integer a=127, b=127; a==b` | `true` | `Integer.valueOf` caches −128..127 |
| 4 | `Integer a=128, b=128; a==b` | `false` | outside the cache, so two different objects. Always use `equals` |
| 5 | for-each over `[a,b,c]`, remove `"b"` | no exception, `[a, c]` | removing the **2nd-to-last** element makes `cursor == size`, so `hasNext()` returns false before the next `next()` call |
| 6 | for-each over `[a,b,c]`, remove `"a"` | `ConcurrentModificationException` | the next `next()` sees `modCount != expectedModCount` |
| 7 | `Arrays.asList("x","y").add("z")` | `UnsupportedOperationException` | fixed-size list backed by the array |
| 8 | `Arrays.asList("x","y").set(0,"z")` | works → `[z, y]` | `set` is allowed and writes through to the array |
| 9 | `Arrays.asList(new int[]{1,2,3}).size()` | `1` | `T` is inferred as `int[]`, giving a `List<int[]>` with one element |
| 10 | `List.of(1,2).contains(null)` | `NullPointerException` | immutable collections reject null even in queries |
| 11 | `new ArrayList<>(List.of(1)).contains(null)` | `false` | ArrayList tolerates null |
| 12 | `HashSet<int[]>` add `new int[]{1}` twice → size | `2` | arrays use identity `equals`/`hashCode` |
| 13 | `HashSet<List>` add `List.of(1)` and `new ArrayList<>(List.of(1))` → size | `1` | `List.equals`/`hashCode` are defined by contents, whatever the implementation |
| 14 | mutate a `List` key after `put` → `map.get(key)` | `null` | the hash changed, so the lookup goes to the wrong bucket |
| 15 | …same map → `containsValue("v")` | `true` | the entry is still there, just unreachable by key (a memory-leak pattern) |
| 16 | `TreeSet(comparing(String::length)).addAll(one,two,three,four)` | `[one, four, three]` | `"two"` compares equal (length 3) to `"one"`, so it's dropped |
| 17 | `TreeSet(CASE_INSENSITIVE_ORDER)` add `"Java"`, `contains("JAVA")` | `true` | TreeSet uses the comparator, not `equals` |
| 18 | `HashSet{1.0, 1.00}.size()` / `TreeSet{1.0, 1.00}.size()` | `2 / 1` | `BigDecimal.equals` compares scale; `compareTo` doesn't |
| 19 | `new PriorityQueue<>(List.of(5,1,4,2,3))` printed | `[1, 2, 4, 5, 3]` | heap array order, not sorted order |
| 20 | `put("a",1)`, then `put("a",2)` return values | `null, 1` | `put` returns the previous value |
| 21 | `HashMap.put(null, 1)` | works | one null key, stored in bucket 0 |
| 22 | `Hashtable.put(null, 1)` | `NullPointerException` | calls `key.hashCode()` directly |
| 23 | `ConcurrentHashMap.put("k", null)` | `NullPointerException` | null values are banned to avoid the "absent vs null" ambiguity |
| 24 | `TreeMap.put(null, 1)` | `NullPointerException` | `compareTo` on null |
| 25 | `Stream.of("a").collect(toMap(k->k, v->null))` | `NullPointerException` | `toMap` uses `HashMap.merge`, which rejects null values |
| 26 | `Stream.of("a","a").collect(toMap(k->k, v->1))` | `IllegalStateException` (Duplicate key) | pass a merge function as the 3rd argument |
| 27 | `unmodifiableList(base)`, then `base.add("b")` → view | `[a, b]` | it's a **view**, not a copy |
| 28 | `sub = parent.subList(0,2); parent.add(5); sub.size()` | `ConcurrentModificationException` | a structural change to the parent invalidates the sublist |
| 29 | `it.next(); it.remove(); it.remove();` | `IllegalStateException` | only one `remove()` per `next()` |
| 30 | `new ArrayDeque<>().offer(null)` | `NullPointerException` | null is the internal empty marker |
| 31 | `new LinkedList<>().offer(null)` | works | LinkedList allows null |
| 32 | `Stack` push 1,2,3 printed / `ArrayDeque` push 1,2,3 printed | `[1, 2, 3] / [3, 2, 1]` | Stack is a Vector (printed bottom → top); ArrayDeque push adds to the head |
| 33 | `Set.of(1, 1)` | `IllegalArgumentException` | duplicates are rejected at creation |
| 34 | `LinkedHashMap` put a, b, then a again | `{a=3, b=2}` | re-inserting a key keeps its original position (insertion order) |
| 35 | `Collections.emptyList().add(x)` | `UnsupportedOperationException` | immutable singleton |
| 36 | `CopyOnWriteArrayList[1,2]`: `for (i : cow) cow.add(i)` | `[1, 2, 1, 2]` | the iterator walks a snapshot, so no infinite loop and no CME |
| 37 | `CHM.computeIfAbsent("a", k -> { chm.computeIfAbsent("a", …) })` | `IllegalStateException` (Recursive update) | Java 9+ detects it; Java 8 could hang |
| 38 | `HashMap.computeIfAbsent("a", k -> { hm.put("b",2); … })` | `ConcurrentModificationException` | Java 9+ checks modCount around the mapping function |
| 39 | `new ArrayList<>(List.of(1,2)).equals(new LinkedList<>(List.of(1,2)))` | `true` | the `List` contract compares elements in order |
| 40 | `new HashSet<>(Set.of(1,2)).equals(new TreeSet<>(Set.of(2,1)))` | `true` | the `Set` contract compares contents |
| 41 | `List.of(1,2).equals(Set.of(1,2))` | `false` | a List is never equal to a Set |
| 42 | sort `[bb,a,cc,d,aa]` by length | `[a, d, bb, cc, aa]` | TimSort is **stable**, so equal elements keep their order |
| 43 | `Collections.binarySearch(List.of(3,1,2), 3)` | `-4` | undefined result on unsorted input |
| 44 | `map.keySet().remove("a")` | removes the entry from the map | `keySet` is a live view |
| 45 | for each key in `keySet()`, `map.put(k, 0)` (existing keys only) | no exception | replacing a value isn't a structural change |
| 46 | `arr[0] = "Z"` after `list = Arrays.asList(arr)` | `[Z, b]` | the list is backed by the array |

---

## Part B — 70 Questions with Answers

### B1. Lists (1–12)
1. **What is the time complexity of `ArrayList.add(0, e)`?** O(n), because every element shifts right by one (`System.arraycopy`).
2. **ArrayList vs array: when is an array better?** For primitives (no boxing), fixed sizes, performance-critical inner loops, and multi-dimensional data.
3. **What happens with `new ArrayList<>(Integer.MAX_VALUE)`?** `OutOfMemoryError` ("Requested array size exceeds VM limit", or "Java heap space").
4. **How do you sort a list in descending order?** `list.sort(Comparator.reverseOrder())` or `Collections.sort(list, Collections.reverseOrder())`.
5. **How do you remove duplicates from an ArrayList?** `new ArrayList<>(new LinkedHashSet<>(list))` keeps order; `list.stream().distinct().toList()` also works.
6. **How do you convert an `int[]` to a `List<Integer>`?** `Arrays.stream(arr).boxed().toList()`, or `IntStream.of(arr).boxed().collect(toList())` if you need it mutable.
7. **How do you find duplicates in a list?** `Set<T> seen = new HashSet<>(); list.stream().filter(x -> !seen.add(x)).collect(toSet())`.
8. **How does `contains` work in an ArrayList?** A linear scan calling `equals`, O(n).
9. **Why does `ArrayList` implement `RandomAccess` but `LinkedList` doesn't?** Indexed access is O(1) for one and O(n) for the other. Generic algorithms check the marker to pick their loop strategy.
10. **Can you add elements to a list returned by `stream().toList()`?** No, it's unmodifiable. `Collectors.toList()` gives an ArrayList (although the spec doesn't guarantee mutability).
11. **How do you get a thread-safe list?** `Collections.synchronizedList` (lock per call, plus a manual lock while iterating) or `CopyOnWriteArrayList` (read-heavy workloads).
12. **How do you reverse an ArrayList without `Collections.reverse`?** Two-pointer swap: `for (i = 0, j = n - 1; i < j; i++, j--) Collections.swap(list, i, j)`. Or use `list.reversed()` (Java 21 view).

### B2. Sets & Maps (13–34)
13. **What happens when two keys have the same hashCode but are not equal?** A collision: both are stored in the same bucket (list or tree), and `equals` tells them apart.
14. **What if `equals` is overridden but `hashCode` isn't?** Equal objects land in different buckets, so you get duplicates in a HashSet and failed lookups in a HashMap.
15. **What if `hashCode` is overridden but `equals` isn't?** Same bucket, but `Object.equals` uses identity, so logically equal keys are treated as different.
16. **Is a `HashMap` iteration order stable?** Not guaranteed. It's deterministic for the same insertion sequence and capacity in practice, but it can change after a resize or a JDK upgrade.
17. **What does `HashMap.newHashMap(100)` do?** (Java 19) Creates a map sized so that 100 entries fit without a resize (capacity 256, because 100 / 0.75 = 134 rounds up to 256).
18. **What capacity do you get from `new HashMap<>(17)`?** 32 (the next power of two).
19. **How would you implement a multimap?** `Map<K, List<V>>` with `computeIfAbsent(k, x -> new ArrayList<>()).add(v)`, or Guava's `ListMultimap`.
20. **How do you sort a map by value?** `map.entrySet().stream().sorted(Map.Entry.comparingByValue()).collect(toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new))`.
21. **How do you find the key with the maximum value?** `Collections.max(map.entrySet(), Map.Entry.comparingByValue()).getKey()`.
22. **What's the difference between `merge` and `compute`?** `merge(k, v, f)` inserts `v` if the key is absent, otherwise calls `f(old, v)`. `compute(k, f)` always calls `f(k, oldOrNull)`. Both remove the entry when the function returns null.
23. **What's the difference between `getOrDefault` and `computeIfAbsent`?** `getOrDefault` doesn't insert anything; `computeIfAbsent` inserts.
24. **When would you use TreeMap over HashMap?** When you need sorted iteration, range views, floor/ceiling or first/last lookups.
25. **Is `TreeMap.get` faster than `HashMap.get`?** No: O(log n) with many comparisons versus O(1) average.
26. **How do you get the first and last keys of a TreeMap?** `firstKey()` / `lastKey()`, or `firstEntry()` / `lastEntry()`. Java 21 also has `sequencedKeySet().getFirst()`.
27. **How would you find all keys in the range [a, b]?** `treeMap.subMap(a, true, b, true)`, a live view.
28. **Why are records good HashMap keys?** They're immutable, and `equals`/`hashCode` are generated from all components.
29. **Can an enum be a HashMap key?** Yes, but `EnumMap` is faster and smaller.
30. **What is `Map.Entry.copyOf`?** (Java 17) It makes an immutable snapshot of an entry, which is useful because entries from `entrySet()` iteration can be live or reused.
31. **What happens if you modify the map in `forEach((k, v) -> map.remove(k))`?** `ConcurrentModificationException` for HashMap.
32. **How do you remove entries that match a condition?** `map.entrySet().removeIf(e -> e.getValue() < 0)` or `map.values().removeIf(...)`.
33. **What's the difference between HashMap's `keySet()` and `Set.copyOf(map.keySet())`?** The first is a live view; the second is an immutable snapshot.
34. **How do you count character frequencies?** `for (char c : s.toCharArray()) freq.merge(c, 1, Integer::sum);` or `int[26]` for lowercase letters (faster).

### B3. Queues, Deques & Heaps (35–44)
35. **Implement a max-heap of custom objects.** `new PriorityQueue<>(Comparator.comparingInt(Task::priority).reversed())`.
36. **What is the complexity of `PriorityQueue.remove(Object)`?** O(n): a linear search, then an O(log n) fix-up.
37. **How do you get the k smallest elements in O(n log k)?** Use a **max**-heap of size k and pop whenever the size exceeds k.
38. **How do you compute a running median?** Two heaps: a max-heap for the lower half and a min-heap for the upper half, rebalanced so their sizes differ by at most 1.
39. **What's the difference between `Queue.remove()` and `Queue.remove(Object)`?** The first removes the head (and throws if empty); the second removes one matching element.
40. **Why is `ArrayDeque` faster than `LinkedList` as a queue?** It uses one contiguous array (no node allocation, cache-friendly), with no per-element GC overhead.
41. **What is a monotonic deque used for?** Sliding-window maximum/minimum in O(n), next-greater-element problems, and some DP optimisations.
42. **How do you implement BFS and DFS with collections?** BFS uses `Queue<T> q = new ArrayDeque<>()`. DFS uses `Deque<T> stack = new ArrayDeque<>()` with push/pop, plus a `Set` of visited nodes.
43. **What happens if you change an element's priority after inserting it into a PriorityQueue?** The heap invariant breaks silently. Remove the element and re-insert it, or use an indexed heap.
44. **Does PriorityQueue allow duplicates?** Yes.

### B4. Iteration, Comparators & Utilities (45–56)
45. **Why can't you use `list.remove()` inside a for-each loop?** The hidden iterator detects the external structural change through `modCount`.
46. **How does for-each work on arrays vs collections?** Arrays compile to an index loop; collections compile to `iterator()`, `hasNext()` and `next()`.
47. **Can `Comparator.compare` return any int?** Yes; only the sign matters. Don't use `a - b` because it can overflow.
48. **What is `Comparator.nullsFirst`?** A wrapper that orders nulls before non-nulls and delegates everything else.
49. **What do `Collections.sort` and `List.sort` use internally?** TimSort (a merge-sort and insertion-sort hybrid): stable, O(n log n) worst case, O(n) on already-sorted data.
50. **What does `Arrays.sort(int[])` use?** Dual-pivot quicksort: not stable, which is fine for primitives.
51. **What is the difference between `Collections.unmodifiableList` and `List.copyOf`?** A view versus an independent immutable copy (see chapter 13).
52. **What is `Collections.nCopies(3, "x")`?** An immutable list of 3 references to the same object, using O(1) memory.
53. **What is `Collections.frequency` / `disjoint`?** Count of occurrences / whether two collections have no elements in common.
54. **What is the difference between `Iterator` and `Spliterator`?** A Spliterator can split itself for parallel processing and reports characteristics (SIZED, ORDERED, …).
55. **What is `Iterable.forEach` vs `Stream.forEach`?** `Iterable.forEach` follows iteration order. `Stream.forEach` on a parallel stream is unordered (use `forEachOrdered` if order matters).
56. **How do you iterate a map in sorted key order?** `new TreeMap<>(map).forEach(...)` or `map.entrySet().stream().sorted(Map.Entry.comparingByKey())`.

### B5. Concurrency (57–70)
57. **Is `Collections.synchronizedMap(m).putIfAbsent()` atomic?** Yes: the wrapper overrides the default methods and synchronizes them.
58. **Is `if (!map.containsKey(k)) map.put(k, v)` safe on a ConcurrentHashMap?** No, it's a check-then-act race. Use `putIfAbsent` or `computeIfAbsent`.
59. **Why doesn't ConcurrentHashMap need a lock for `get`?** Volatile reads of the table, nodes and values, together with safe publication by writers (see chapter 16).
60. **Is ConcurrentHashMap's `size()` exact?** It's a moment-in-time estimate under concurrent updates.
61. **What does "weakly consistent iterator" mean?** It never throws CME, it traverses elements as they existed at some point, and it may or may not reflect later modifications.
62. **When is CopyOnWriteArrayList a bad choice?** For frequent writes or large lists, because every write is an O(n) copy and produces garbage.
63. **ArrayBlockingQueue vs LinkedBlockingQueue?** A bounded array with one lock versus optionally bounded nodes with two locks. LBQ usually has higher throughput but generates more garbage.
64. **What does `SynchronousQueue` do?** A zero-capacity hand-off. `Executors.newCachedThreadPool` uses it.
65. **Which queue does `Executors.newFixedThreadPool` use, and what's the risk?** An unbounded `LinkedBlockingQueue`. Under load, tasks pile up and can cause an OOM. Use a bounded queue plus a rejection policy.
66. **What is `ConcurrentHashMap.newKeySet()`?** A concurrent Set backed by CHM.
67. **What is `ConcurrentSkipListMap` for?** A concurrent sorted map: thread-safe floor/ceiling lookups and sorted iteration.
68. **What is `Collections.synchronizedList(list).iterator()` safe for?** Nothing, on its own. You must wrap the iteration in `synchronized(list) { … }`.
69. **What are `BlockingQueue.drainTo` and `poll(timeout)` used for?** Batch consumption (e.g. writing 100 messages per DB transaction), and graceful shutdown or heartbeat loops.
70. **How do you make an existing HashMap read-only and safely shared across threads?** Build it fully, then publish `Map.copyOf(map)` through a `final` or `volatile` field. Immutable objects that are safely published need no locks.

---

## Part C — Coding questions asked most often (solutions in `src/solutions`)
Two Sum · Group Anagrams · Top-K Frequent · LRU Cache · Valid Parentheses · Sliding Window Max · Merge K Sorted Lists · First Non-Repeating Char · Longest Consecutive Sequence · Min Stack · Kth Largest · Calendar Booking (TreeMap) · Word Frequency.

**Also practise** (patterns from chapter 15's extra exercises): LFU cache, running median, queue with two stacks, isomorphic strings, k closest points, design a leaderboard, design Twitter feed (`HashMap<User, Deque<Tweet>>` + k-way merge with a PriorityQueue), time-based key-value store (`HashMap<String, TreeMap<Long, String>>` + `floorEntry`).

➡️ Next: [19 — Senior / 10+ Years Interview Questions](19-Senior-10-Plus-Years-Interview-Questions.md)

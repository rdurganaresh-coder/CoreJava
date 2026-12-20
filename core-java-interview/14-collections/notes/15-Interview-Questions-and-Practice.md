# 15 — Interview Questions & Practice Problems

## Part A — 50 Interview Questions (with short answers)

### Basics
1. **Collection vs Collections?** `Collection` is the root interface; `Collections` is a utility class of static methods.
2. **Why doesn't Map extend Collection?** A map holds pairs; `add(E)` makes no sense — it has `put(K,V)`. Views (`keySet`, `values`, `entrySet`) are collections.
3. **List vs Set vs Map?** Ordered with duplicates / unique elements / key→value.
4. **Can collections hold primitives?** No; autoboxing converts `int`→`Integer`. Use primitive arrays or `IntStream` for performance.
5. **What is `RandomAccess`?** Marker interface: `get(i)` is fast (ArrayList, Vector). Algorithms like `Collections.binarySearch` choose index-based loops if present.
6. **What are optional operations?** Mutators that may throw `UnsupportedOperationException` (immutable lists, `Arrays.asList` add).

### List
7. **ArrayList vs LinkedList?** Array (O(1) get, cache-friendly) vs doubly linked (O(1) ends, O(n) get). Default to ArrayList.
8. **ArrayList default capacity & growth?** 10 (lazily), grows 1.5×.
9. **ArrayList vs Vector?** Vector synchronized, grows 2×, legacy.
10. **How to make ArrayList thread-safe?** `Collections.synchronizedList`, `CopyOnWriteArrayList`.
11. **`remove(int)` vs `remove(Object)` trap?** For `List<Integer>`, `remove(1)` removes index 1.
12. **Arrays.asList vs List.of?** asList: fixed size, allows set & null, backed by array. List.of: fully immutable, no nulls.
13. **How to remove duplicates keeping order?** `new ArrayList<>(new LinkedHashSet<>(list))` or `stream().distinct()`.
14. **How to reverse a list?** `Collections.reverse(list)` or `list.reversed()` (view, Java 21).
15. **subList pitfalls?** It's a view; structural changes to parent invalidate it (CME).

### Set
16. **How does HashSet ensure uniqueness?** Backed by HashMap; elements are keys; `put` returns non-null for duplicates.
17. **HashSet vs LinkedHashSet vs TreeSet?** none / insertion / sorted order; O(1)/O(1)/O(log n).
18. **Why can't TreeSet store null?** `compareTo(null)` throws NPE.
19. **TreeSet uses equals?** No — uses `compareTo/compare`; compare==0 ⇒ duplicate.
20. **What happens if you mutate a key in a HashSet?** Object becomes unreachable via `contains/remove` (wrong bucket).

### Map
21. **How does HashMap work internally?** hash → spread (h ^ h>>>16) → index (n-1)&hash → bucket list/tree → equals check.
22. **What is a collision?** Different keys, same bucket. Resolved by chaining; Java 8 treeifies at 8 nodes (capacity ≥ 64).
23. **Load factor & threshold?** 0.75; resize at capacity×0.75 (12 for 16), doubles capacity.
24. **Why capacity power of two?** Fast bitmask instead of modulo; cheap split on resize.
25. **Null keys?** HashMap: one (bucket 0). Hashtable/ConcurrentHashMap: none. TreeMap: none (natural order).
26. **HashMap vs Hashtable?** Unsynchronized + nulls vs synchronized + no nulls.
27. **HashMap vs ConcurrentHashMap?** CHM: thread-safe via CAS + bucket locks, no nulls, weakly consistent iterators.
28. **HashMap vs TreeMap vs LinkedHashMap?** none / sorted / insertion-or-access order.
29. **How to iterate a map efficiently?** `entrySet()` or `forEach((k,v)->…)`.
30. **What happens if `hashCode` returns a constant?** All entries in one bucket → O(log n) (tree) or O(n) — still correct, just slow.
31. **Can we use a mutable key?** Possible but dangerous; prefer immutable keys (String, records).
32. **`equals` and `hashCode` contract?** Equal objects must have equal hash codes; not vice versa.
33. **How to implement LRU cache?** `LinkedHashMap(cap, 0.75f, true)` + `removeEldestEntry`, or HashMap + doubly linked list (see solution).
34. **`computeIfAbsent` vs `putIfAbsent`?** computeIfAbsent evaluates lazily and returns the (new or existing) value; putIfAbsent always builds the value and returns the old one.
35. **What is WeakHashMap?** Keys weakly referenced; entries removed after GC.
36. **IdentityHashMap?** Uses `==` instead of `equals`.
37. **EnumMap advantage?** Array indexed by ordinal — fastest & compact.

### Queue/Deque
38. **poll vs remove, peek vs element?** First returns null on empty; second throws.
39. **PriorityQueue internals?** Binary min-heap in an array; offer/poll O(log n); iterator unordered.
40. **How to make a max-heap?** `new PriorityQueue<>(Comparator.reverseOrder())`.
41. **Why ArrayDeque over Stack?** No synchronization, no index methods, faster.
42. **Why does ArrayDeque reject null?** null marks empty slots; `poll` returns null for empty.

### Iteration & concurrency
43. **Fail-fast vs fail-safe?** modCount check throws CME vs snapshot/weakly consistent iterators.
44. **How to remove while iterating?** `iterator.remove()` or `removeIf`.
45. **Iterator vs ListIterator?** ListIterator: bidirectional, add/set, indexes.
46. **CopyOnWriteArrayList — when?** Many reads, few writes (listeners).
47. **BlockingQueue put vs offer?** put blocks when full; offer returns false (or waits with timeout).
48. **Comparable vs Comparator?** Natural order inside class vs external multiple orderings.
49. **Unmodifiable vs immutable?** View that reflects backing changes vs truly fixed contents.
50. **Sequenced collections (Java 21)?** Unified `getFirst/getLast/addFirst/addLast/removeFirst/removeLast/reversed` for List, Deque, LinkedHashSet, SortedSet, LinkedHashMap, SortedMap.

---

## Part B — Practice Problems (solutions in `src/solutions`)

| # | Problem | Key Collection(s) | Complexity | Solution |
|---|---------|-------------------|-----------|----------|
| 1 | Two Sum | `HashMap` | O(n) | [TwoSum.java](../src/main/java/com/javaprep/collections/solutions/TwoSum.java) |
| 2 | Group Anagrams | `HashMap<String, List>` | O(n·k log k) | [GroupAnagrams.java](../src/main/java/com/javaprep/collections/solutions/GroupAnagrams.java) |
| 3 | Top K Frequent Elements | `HashMap` + `PriorityQueue` | O(n log k) | [TopKFrequent.java](../src/main/java/com/javaprep/collections/solutions/TopKFrequent.java) |
| 4 | LRU Cache (2 ways) | `LinkedHashMap` / `HashMap` + DLL | O(1) | [LRUCache.java](../src/main/java/com/javaprep/collections/solutions/LRUCache.java) |
| 5 | Valid Parentheses | `ArrayDeque` (stack) + `Map` | O(n) | [ValidParentheses.java](../src/main/java/com/javaprep/collections/solutions/ValidParentheses.java) |
| 6 | Sliding Window Maximum | `ArrayDeque` (monotonic) | O(n) | [SlidingWindowMax.java](../src/main/java/com/javaprep/collections/solutions/SlidingWindowMax.java) |
| 7 | Merge K Sorted Lists | `PriorityQueue` | O(N log k) | [MergeKSortedLists.java](../src/main/java/com/javaprep/collections/solutions/MergeKSortedLists.java) |
| 8 | First Non-Repeating Character | `LinkedHashMap` | O(n) | [FirstNonRepeatingChar.java](../src/main/java/com/javaprep/collections/solutions/FirstNonRepeatingChar.java) |
| 9 | Longest Consecutive Sequence | `HashSet` | O(n) | [LongestConsecutiveSequence.java](../src/main/java/com/javaprep/collections/solutions/LongestConsecutiveSequence.java) |
| 10 | Min Stack | `ArrayDeque` | O(1) | [MinStack.java](../src/main/java/com/javaprep/collections/solutions/MinStack.java) |
| 11 | Kth Largest in a Stream | `PriorityQueue` (min-heap size k) | O(log k) | [KthLargest.java](../src/main/java/com/javaprep/collections/solutions/KthLargest.java) |
| 12 | Meeting Rooms / Booking | `TreeMap` floor/ceiling | O(log n) | [IntervalScheduling.java](../src/main/java/com/javaprep/collections/solutions/IntervalScheduling.java) |
| 13 | Word Frequency (sorted output) | `HashMap.merge` + sort + `TreeMap` | O(n log n) | [WordFrequencyCounter.java](../src/main/java/com/javaprep/collections/solutions/WordFrequencyCounter.java) |

### Extra exercises (try yourself)
1. Implement your own `ArrayList` with `add`, `get`, `remove`, `grow` (hint: look at `CustomHashMap.java` style).
2. Find the intersection of two arrays with duplicates (`HashMap` counts).
3. Check if two strings are isomorphic (two `HashMap`s).
4. Implement a queue using two stacks.
5. Running median of a stream (two `PriorityQueue`s).
6. Design a leaderboard with `TreeMap<Integer, Set<String>>`.
7. Return the k closest points to origin (max-heap of size k).
8. Implement an LFU cache (`HashMap` + `LinkedHashSet` per frequency).


➡️ Next: [16 — Internal Working Deep Dive](16-Internal-Working-Deep-Dive.md) · More questions: [18 — Complete Q&A](18-Interview-Questions-Complete.md) · [19 — Senior / 10+ yrs](19-Senior-10-Plus-Years-Interview-Questions.md)

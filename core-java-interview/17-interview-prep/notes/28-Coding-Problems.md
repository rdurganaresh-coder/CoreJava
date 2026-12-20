# 28 — Coding Problems: Where Every Solution Lives

All solutions are runnable, self-checking (✔/✘ output) and most have JUnit tests. Complexity is noted in the source.

## Strings (module 03 — [`StringProblems`](../../03-strings/src/main/java/com/javaprep/strings/StringProblems.java))
reverse · palindrome (ignoring punctuation) · anagram · first non-repeating character · run-length compression · longest substring without repeats (sliding window) · reverse words · vowels vs consonants · permutations · rotation check · longest palindromic substring · atoi with overflow

## Arrays, numbers, DP (this module — [`CodingProblems`](../src/main/java/com/javaprep/interviewprep/CodingProblems.java))
two sum · Kadane · binary search (overflow-safe) · merge intervals · rotate array · missing number (XOR) · majority element (Boyer–Moore) · spiral matrix · move zeros · next greater element (monotonic stack) · LIS (n log n) · trapping rain water · coin change · sieve of Eratosthenes · Fibonacci · reverse integer · Armstrong · GCD · swap without temp

## Java 8 streams (module 09 — [`StreamProblems`](../../09-functional-streams/src/main/java/com/javaprep/functionalstreams/StreamProblems.java))
30 employee/number/string questions: count by gender, average salary per department, second-highest salary, top-N, highest paid per department, partitioning, duplicates, first non-repeated character, group anagrams…

## Collections (module 14 — `solutions/`)
LRU cache · two sum · group anagrams · top-K frequent · K-th largest · sliding-window maximum · longest consecutive sequence · merge K sorted lists · min stack · valid parentheses · interval scheduling · word frequency · first non-repeating char; plus 16 from-scratch collection implementations (HashMap with treeification, TreeMap red-black tree, ConcurrentHashMap…)

## Concurrency (module 15 — `solutions/`)
print in order · odd/even printer (3 ways) · round-robin printer · FooBar/ZeroEvenOdd/H2O · FizzBuzz multithreaded · dining philosophers (4 strategies) · producer–consumer (4 ways) · readers–writers · bank transfer without deadlock · parallel merge sort · concurrent web crawler · token-bucket rate limiter · thread-safe singletons (6 ways) · memoizer · parallel matrix multiply

## Files and I/O (module 10 — [`FileProblems`](../../10-io-nio-serialization/src/main/java/com/javaprep/ionioserialization/FileProblems.java))
top-K words in a big file · k-way merge of sorted files · `tail -n` with a ring buffer · CSV parsing with quotes

## Dates (module 11 — [`DateTimeProblems`](../../11-date-time/src/main/java/com/javaprep/datetime/DateTimeProblems.java))
age · working days · days to next birthday (Feb 29) · overlapping meetings · SLA deadline in business hours · token expiry with an injected Clock

## Design / LLD
| Problem | Where |
|---|---|
| Immutable class | [`ImmutableClassDesign`](../../04-oop/src/main/java/com/javaprep/oop/ImmutableClassDesign.java) |
| Exception hierarchy + HTTP mapping | [`BankingExceptionHierarchy`](../../06-exceptions/src/main/java/com/javaprep/exceptions/BankingExceptionHierarchy.java) |
| Generic stack, type-safe container, self-typed builder | [`TypeSafeContainers`](../../07-generics/src/main/java/com/javaprep/generics/TypeSafeContainers.java) |
| DI container, AOP proxy, JSON serializer | module 08 |
| Expression language (parser, evaluator, simplifier, derivative) | [`ExpressionEvaluator`](../../12-modern-java/src/main/java/com/javaprep/modernjava/ExpressionEvaluator.java) |
| Parking lot (thread-safe) | [`ParkingLotDesign`](../../16-design-patterns/src/main/java/com/javaprep/designpatterns/ParkingLotDesign.java) |
| Mini JVM, mini GC, custom class loader | modules 01, 13 |

## A method for solving problems live
1. Restate the problem and confirm input sizes, edge cases (empty, null, duplicates, negatives, overflow).
2. Say the brute force and its complexity first.
3. Improve: hash map (lookups), two pointers / sliding window (contiguous ranges), sorting + sweep (intervals), heap (top-K), monotonic stack (next greater), binary search (sorted / answer space), DP (overlapping subproblems), BFS/DFS (graphs).
4. Code cleanly with good names; handle edge cases.
5. Walk through a small example by hand, then state the time and space complexity.

➡️ Next: [29 — Study Plan](29-Study-Plan.md)

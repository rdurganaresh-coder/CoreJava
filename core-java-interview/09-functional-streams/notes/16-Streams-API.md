# 16 — The Streams API: Every Operation, Collectors, Internals, Parallelism

## 1. A stream is a lazy pipeline
```
source ──► intermediate op ──► intermediate op ──► … ──► terminal op
(collection, array,   (lazy: build the pipeline,       (triggers execution, produces a result
 generator, file…)     return a new Stream)              or side effect; the stream is then consumed)
```
* **Lazy**: nothing runs until the terminal operation.
* **Vertical execution**: each element flows through the whole chain before the next one starts (not stage by stage), which enables **short-circuiting** (`findFirst`, `limit`, `anyMatch` can stop early, even on infinite streams).
* **Single use**: reusing a stream throws `IllegalStateException: stream has already been operated upon or closed`.
* **No storage**: a stream doesn't hold elements; it doesn't modify its source.

## 2. Internals: Spliterator + Sink chain
```mermaid
flowchart LR
    S["Spliterator<br/>(tryAdvance / forEachRemaining / trySplit)"] --> H[Head stage]
    H --> F["filter stage<br/>Sink: if (p.test(t)) downstream.accept(t)"]
    F --> M["map stage<br/>Sink: downstream.accept(f.apply(t))"]
    M --> T["terminal Sink<br/>(collect / reduce / forEach)"]
```
* Each intermediate op creates a `StatelessOp` or `StatefulOp` linked to the previous stage (`ReferencePipeline`).
* At the terminal op, the stages are wrapped into a chain of `Sink`s (each with `begin(size)`, `accept(t)`, `end()`, `cancellationRequested()`); the spliterator pushes elements into the first sink.
* **Stream flags** (SIZED, DISTINCT, SORTED, ORDERED…) let ops skip work: `sorted()` on an already SORTED stream is a no-op, `distinct()` on a `Set` source is free, and since JDK 9 `count()` on a SIZED source may not run the pipeline at all (so `peek` side effects may not happen!).
* **Stateful ops** (`sorted`, `distinct`) buffer elements: `sorted` collects everything in `end()` before pushing downstream (a barrier).
* `src/main/java/.../MyStream.java` re-implements this design: a lazy pipeline of stages, sink chain, short-circuiting, and stateful sorted/distinct.

## 3. Creating streams
`collection.stream()`, `parallelStream()`, `Stream.of(a, b)`, `Stream.ofNullable(x)` (9), `Arrays.stream(arr[, from, to])`, `Stream.empty()`, `Stream.iterate(seed, f)` (infinite), `Stream.iterate(seed, hasNext, next)` (9, like a for loop), `Stream.generate(supplier)`, `Stream.concat(a, b)`, `Stream.builder()`, `IntStream.range(0, n)` / `rangeClosed`, `String.chars()`, `String.lines()`, `Files.lines(path)` (close it!), `BufferedReader.lines()`, `Pattern.splitAsStream`, `Random.ints()`, `map.entrySet().stream()`.

## 4. Every intermediate operation

| Operation | Stateful? | Notes |
|---|---|---|
| `filter(Predicate)` | no | |
| `map(Function)` | no | |
| `mapToInt/Long/Double/Obj` | no | switch between object and primitive streams |
| `flatMap(Function<T, Stream<R>>)` | no | one-to-many, flattens |
| `mapMulti(BiConsumer<T, Consumer<R>>)` (16) | no | imperative flatMap without creating streams |
| `distinct()` | **yes** | uses `equals`/`hashCode`; keeps the first occurrence (in ordered streams) |
| `sorted()`, `sorted(Comparator)` | **yes** | stable for ordered streams |
| `peek(Consumer)` | no | for debugging only |
| `limit(n)` | yes (short-circuit) | |
| `skip(n)` | yes | |
| `takeWhile(Predicate)` (9) | short-circuit | stops at the first failure |
| `dropWhile(Predicate)` (9) | | drops until the first failure |
| `boxed()`, `asLongStream()`, `asDoubleStream()` | no | primitive streams |
| `parallel()`, `sequential()`, `unordered()`, `onClose(Runnable)` | — | flags (the last call wins for parallel/sequential) |
| `gather(Gatherer)` (24) | depends | custom intermediate ops: `Gatherers.windowFixed`, `windowSliding`, `fold`, `scan`, `mapConcurrent` |

## 5. Every terminal operation

| Operation | Returns | Short-circuit |
|---|---|---|
| `forEach(Consumer)` / `forEachOrdered` | void | |
| `collect(Collector)` / `collect(supplier, accumulator, combiner)` | R | |
| `toList()` (16) | unmodifiable `List` (allows nulls) | |
| `toArray()` / `toArray(String[]::new)` | array | |
| `reduce(identity, op)` / `reduce(op)` → Optional / `reduce(identity, accumulator, combiner)` | T / Optional / U | |
| `count()` | long | |
| `min(cmp)` / `max(cmp)` | Optional | |
| `findFirst()` / `findAny()` | Optional | ✔ |
| `anyMatch` / `allMatch` / `noneMatch` | boolean | ✔ (an **empty** stream: `allMatch` → true, `anyMatch` → false) |
| `iterator()`, `spliterator()` | escape hatches | |
| `IntStream.sum()`, `average()`, `summaryStatistics()` | int / OptionalDouble / IntSummaryStatistics | |

## 6. Collectors (all of them)
* To collections: `toList()`, `toSet()`, `toCollection(TreeSet::new)`, `toUnmodifiableList/Set/Map`.
* To maps: `toMap(k, v)` → **`IllegalStateException` on duplicate keys**; `toMap(k, v, merge)`; `toMap(k, v, merge, TreeMap::new)`; `toConcurrentMap`. `toMap` throws an NPE on **null values** (it uses `merge`).
* Strings: `joining()`, `joining(", ")`, `joining(", ", "[", "]")`.
* Grouping: `groupingBy(classifier)` → `Map<K, List<T>>`; `groupingBy(classifier, downstream)`; `groupingBy(classifier, mapFactory, downstream)`; `groupingByConcurrent`.
* `partitioningBy(predicate[, downstream])` → `Map<Boolean, …>` with **both** keys always present.
* Downstream collectors: `counting()`, `summingInt/Long/Double`, `averagingInt/…`, `minBy`, `maxBy`, `mapping(f, downstream)`, `filtering(p, downstream)` (9), `flatMapping(f, downstream)` (9), `reducing(…)`, `collectingAndThen(downstream, finisher)`, `summarizingInt/…`, `teeing(c1, c2, merger)` (12).
* Custom: `Collector.of(supplier, accumulator, combiner, finisher, characteristics…)` (characteristics: `IDENTITY_FINISH`, `UNORDERED`, `CONCURRENT`).

```java
Map<String, Double> avgSalaryByDept = emps.stream()
        .collect(groupingBy(Employee::dept, TreeMap::new, averagingDouble(Employee::salary)));
Map<String, Optional<Employee>> topPaid = emps.stream().collect(groupingBy(Employee::dept, maxBy(comparingDouble(Employee::salary))));
Map<String, List<String>> namesByDept = emps.stream().collect(groupingBy(Employee::dept, mapping(Employee::name, toList())));
var minMax = nums.stream().collect(teeing(minBy(naturalOrder()), maxBy(naturalOrder()), (mn, mx) -> mn.get() + ".." + mx.get()));
```

## 7. `reduce` correctly
`reduce(identity, accumulator, combiner)` requires: the identity is a true identity for the combiner (`0` for sum, `1` for product, `""` for concatenation), and the accumulator is **associative** and stateless. Wrong identity in parallel: `Stream.of(1,2,3).parallel().reduce(10, Integer::sum)` gives `36` (the identity is added once per chunk), not 16.

## 8. Parallel streams
* Use the **common ForkJoinPool** (cores − 1 threads), shared by the whole JVM.
* Splitting depends on the source: `ArrayList`, arrays and `IntStream.range` split well; `LinkedList`, `Stream.iterate` and I/O sources split badly.
* Worth it only for large, CPU-bound, stateless work (N × Q > ~10,000: elements times cost per element).
* Pitfalls: shared mutable state (`list.add` from `forEach` → lost elements or exceptions), `findFirst`/`limit`/`sorted` are expensive on ordered parallel streams (use `findAny`, `unordered()`), blocking I/O starves the common pool, `forEach` order isn't defined (use `forEachOrdered`).
* Run in a custom pool: `pool.submit(() -> list.parallelStream()…).get()`.

## 9. Common mistakes
1. Reusing a stream.
2. Side effects in `map` or `filter`; collecting with `forEach(list::add)` instead of `collect`.
3. `toMap` with duplicate keys or null values.
4. Expecting `peek` to run (it won't if the terminal op can skip work, like `count()` on a SIZED source).
5. Forgetting to close `Files.lines` (use try-with-resources).
6. `Stream<Integer>` instead of `IntStream` in numeric code (boxing).
7. `sorted()` on elements that aren't `Comparable` → `ClassCastException` at the terminal op.
8. Infinite streams without a short-circuiting op.
9. Using streams where a loop is clearer (index-based logic, early `return`, checked exceptions).

## 10. Interview questions
1. **Intermediate vs terminal operations?** Lazy and return a stream vs trigger evaluation and produce a result.
2. **`map` vs `flatMap`?** One-to-one vs one-to-many with flattening (`Stream<List<T>>` → `Stream<T>`).
3. **`findFirst` vs `findAny`?** Encounter order vs any element (cheaper in parallel).
4. **Why is a stream lazy, and what does that buy you?** Fusion of operations into one pass, short-circuiting, infinite streams, no intermediate collections.
5. **Collection vs Stream?** A data structure (stored, iterable many times, eager) vs a computation (lazy, single use, possibly infinite).
6. **`Collectors.toList()` vs `Stream.toList()`?** Unspecified mutable list (an ArrayList in practice) vs an unmodifiable list (both allow nulls; `Collectors.toUnmodifiableList()` doesn't).
7. **Which ops are stateful? Short-circuiting?** `sorted`, `distinct`, `limit`, `skip`; `limit`, `findFirst/Any`, `anyMatch/allMatch/noneMatch`, `takeWhile`.
8. **How do you debug a stream?** `peek`, breaking the chain into variables, the IntelliJ stream debugger.

▶ Run: [`StreamsDemo`](../src/main/java/com/javaprep/functionalstreams/StreamsDemo.java) · [`MyStream`](../src/main/java/com/javaprep/functionalstreams/MyStream.java) · [`StreamProblems`](../src/main/java/com/javaprep/functionalstreams/StreamProblems.java) (30 classic interview stream questions)

➡️ Next: [17 — Optional](17-Optional.md)

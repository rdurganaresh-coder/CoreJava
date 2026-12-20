# 14 — Streams with Collections (Collectors)

```mermaid
flowchart LR
    S[Collection.stream] --> I1[filter] --> I2[map] --> I3[sorted] --> T[collect / toList / forEach / reduce]
```
* Source: `collection.stream()`, `Arrays.stream()`, `Stream.of()`, `map.entrySet().stream()`.
* Intermediate (lazy): `filter`, `map`, `flatMap`, `distinct`, `sorted`, `limit`, `skip`, `peek`, `mapToInt`, `takeWhile`, `dropWhile`.
* Terminal: `collect`, `toList()`, `forEach`, `reduce`, `count`, `min`, `max`, `anyMatch`, `allMatch`, `noneMatch`, `findFirst`, `findAny`, `toArray`.

## Collectors reference
| Collector | Result | Example |
|-----------|--------|---------|
| `toList()` / `toSet()` | `List` / `Set` | |
| `toCollection(TreeSet::new)` | chosen collection | |
| `toMap(keyFn, valFn)` | `Map` (dup key → `IllegalStateException`) | |
| `toMap(keyFn, valFn, mergeFn)` | handles dups | `toMap(w -> w, w -> 1, Integer::sum)` |
| `toMap(k, v, merge, LinkedHashMap::new)` | chosen map type | |
| `groupingBy(classifier)` | `Map<K, List<T>>` | `groupingBy(String::length)` |
| `groupingBy(classifier, downstream)` | | `groupingBy(f, counting())` |
| `groupingBy(classifier, mapFactory, downstream)` | | `groupingBy(f, TreeMap::new, toList())` |
| `partitioningBy(predicate)` | `Map<Boolean, List<T>>` | even/odd |
| `counting()` | `Long` | |
| `summingInt/Long/Double` | sum | |
| `averagingInt/…` | `Double` | |
| `minBy(cmp)` / `maxBy(cmp)` | `Optional<T>` | |
| `mapping(fn, downstream)` | | `groupingBy(dept, mapping(Emp::name, toList()))` |
| `filtering(pred, downstream)` (9) | | |
| `flatMapping(fn, downstream)` (9) | | |
| `joining(", ", "[", "]")` | `String` | |
| `summarizingInt(fn)` | `IntSummaryStatistics` (count,sum,min,avg,max) | |
| `reducing(identity, op)` | | |
| `collectingAndThen(c, finisher)` | | `collectingAndThen(toList(), Collections::unmodifiableList)` |
| `teeing(c1, c2, merger)` (12) | combine two collectors | |
| `toUnmodifiableList/Set/Map` (10) | | |

```java
record Emp(String name, String dept, double salary) {}
List<Emp> emps = List.of(new Emp("A","IT",100), new Emp("B","HR",80), new Emp("C","IT",120));

Map<String, List<Emp>> byDept = emps.stream().collect(Collectors.groupingBy(Emp::dept));
Map<String, Long> countByDept = emps.stream().collect(Collectors.groupingBy(Emp::dept, Collectors.counting()));
Map<String, Double> avgSal = emps.stream().collect(Collectors.groupingBy(Emp::dept, Collectors.averagingDouble(Emp::salary)));
Map<Boolean, List<Emp>> rich = emps.stream().collect(Collectors.partitioningBy(e -> e.salary() > 90));
Optional<Emp> top = emps.stream().max(Comparator.comparingDouble(Emp::salary));
String names = emps.stream().map(Emp::name).collect(Collectors.joining(", "));
Map<String, Double> highestPerDept = emps.stream().collect(
        Collectors.toMap(Emp::dept, Emp::salary, Math::max, TreeMap::new));
```

▶️ Code: [`src/demos/StreamsCollectorsDemo.java`](../src/main/java/com/javaprep/collections/demos/StreamsCollectorsDemo.java)
➡️ Next: [15 — Interview Questions & Practice](15-Interview-Questions-and-Practice.md)

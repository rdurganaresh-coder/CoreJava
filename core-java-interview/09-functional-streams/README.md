# 09-functional-streams

**Level 2 · 2–5 yrs** — Lambdas (invokedynamic + LambdaMetafactory), functional interfaces, method references, every stream operation and collector, parallel streams, Optional; a lazy stream engine from scratch.

## Notes

- [15 — Lambdas, Functional Interfaces, Method References](notes/15-Lambdas-Functional-Interfaces.md)
- [16 — The Streams API: Every Operation, Collectors, Internals, Parallelism](notes/16-Streams-API.md)
- [17 — Optional: Purpose, Every Method, Rules](notes/17-Optional.md)
- [AllAboutLambdas examples: file map, bugs fixed, interview points](notes/AllAboutLambdas-Examples.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`LambdasDemo`](src/main/java/com/javaprep/functionalstreams/LambdasDemo.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.LambdasDemo` |
| [`MyLambdaFactory`](src/main/java/com/javaprep/functionalstreams/MyLambdaFactory.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyLambdaFactory` |
| [`MyOptional`](src/main/java/com/javaprep/functionalstreams/MyOptional.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyOptional` |
| [`MyStream`](src/main/java/com/javaprep/functionalstreams/MyStream.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyStream` |
| [`StreamProblems`](src/main/java/com/javaprep/functionalstreams/StreamProblems.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.StreamProblems` |
| [`StreamsDemo`](src/main/java/com/javaprep/functionalstreams/StreamsDemo.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.StreamsDemo` |

## AllAboutLambdas examples (package `allaboutlambdas`)

The book project's examples, ported to this module's style: same data, all calls running, Java 21 records. [File-by-file map, bugs fixed, interview points](notes/AllAboutLambdas-Examples.md).

| Program | Covers | Run |
|---|---|---|
| [`LambdaBasicsDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/LambdaBasicsDemo.java) | anonymous class → lambda, syntax forms, custom FI vs Predicate, capture, `this`, intersection types | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.LambdaBasicsDemo` |
| [`DefaultMethodsDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/DefaultMethodsDemo.java) | default & static interface methods, the 3 conflict rules, `X.super` | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.DefaultMethodsDemo` |
| [`FunctionCatalogDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/FunctionCatalogDemo.java) | Predicate, Function, Consumer, Supplier, Bi-*, operators, primitive specialisations | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.FunctionCatalogDemo` |
| [`MethodReferencesDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/MethodReferencesDemo.java) | static, bound, unbound, constructor and array references; eager receiver gotcha | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.MethodReferencesDemo` |
| [`StreamOperationsDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/StreamOperationsDemo.java) | creating streams, laziness, filter/map/flatMap, collect, distinct/limit/skip, find/match, reduce, Optional | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.StreamOperationsDemo` |
| [`AdvancedCollectorsDemo`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/AdvancedCollectorsDemo.java) | custom collect, groupingBy, partitioningBy, statistics, parallel streams & ForkJoinPool | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.allaboutlambdas.AdvancedCollectorsDemo` |

Shared data: [`SampleData`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/SampleData.java) · records in [`domain/`](src/main/java/com/javaprep/functionalstreams/allaboutlambdas/domain).

## Tests

`mvn -pl 09-functional-streams test` runs: `MyStreamTest`, `AllAboutLambdasTest` (runs the six programs above and fails on any ✘)

⬅️ [All modules](../README.md)

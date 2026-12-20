# 09-functional-streams

**Level 2 · 2–5 yrs** — Lambdas (invokedynamic + LambdaMetafactory), functional interfaces, method references, every stream operation and collector, parallel streams, Optional; a lazy stream engine from scratch.

## Notes

- [15 — Lambdas, Functional Interfaces, Method References](notes/15-Lambdas-Functional-Interfaces.md)
- [16 — The Streams API: Every Operation, Collectors, Internals, Parallelism](notes/16-Streams-API.md)
- [17 — Optional: Purpose, Every Method, Rules](notes/17-Optional.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`LambdasDemo`](src/main/java/com/javaprep/functionalstreams/LambdasDemo.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.LambdasDemo` |
| [`MyLambdaFactory`](src/main/java/com/javaprep/functionalstreams/MyLambdaFactory.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyLambdaFactory` |
| [`MyOptional`](src/main/java/com/javaprep/functionalstreams/MyOptional.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyOptional` |
| [`MyStream`](src/main/java/com/javaprep/functionalstreams/MyStream.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.MyStream` |
| [`StreamProblems`](src/main/java/com/javaprep/functionalstreams/StreamProblems.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.StreamProblems` |
| [`StreamsDemo`](src/main/java/com/javaprep/functionalstreams/StreamsDemo.java) | `mvn -q -pl 09-functional-streams exec:java -Dexec.mainClass=com.javaprep.functionalstreams.StreamsDemo` |

## Tests

`mvn -pl 09-functional-streams test` runs: `MyStreamTest`

⬅️ [All modules](../README.md)

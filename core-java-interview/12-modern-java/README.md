# 12-modern-java

**Level 2 · 2–5 yrs** — Records, sealed types, pattern matching (instanceof, switch, record patterns), data-oriented programming, every feature from Java 8 to 28.

## Notes

- [18 — Records, Sealed Types and Pattern Matching (Data-Oriented Programming)](notes/18-Records-Sealed-Pattern-Matching.md)
- [22 — Java 8 → 28: Every Important Feature by Version](notes/22-Java-Versions-8-to-28.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`ExpressionEvaluator`](src/main/java/com/javaprep/modernjava/ExpressionEvaluator.java) | `mvn -q -pl 12-modern-java exec:java -Dexec.mainClass=com.javaprep.modernjava.ExpressionEvaluator` |
| [`ModernApisDemo`](src/main/java/com/javaprep/modernjava/ModernApisDemo.java) | `mvn -q -pl 12-modern-java exec:java -Dexec.mainClass=com.javaprep.modernjava.ModernApisDemo` |
| [`RecordsSealedPatternsDemo`](src/main/java/com/javaprep/modernjava/RecordsSealedPatternsDemo.java) | `mvn -q -pl 12-modern-java exec:java -Dexec.mainClass=com.javaprep.modernjava.RecordsSealedPatternsDemo` |

## Tests

`mvn -pl 12-modern-java test` runs: `ExpressionEvaluatorTest`

⬅️ [All modules](../README.md)

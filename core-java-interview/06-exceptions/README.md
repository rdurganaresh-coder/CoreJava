# 06-exceptions

**Level 1 · 0–2 yrs** — Hierarchy, finally semantics, try-with-resources desugaring, suppressed exceptions, chaining, custom hierarchies, cost of stack traces.

## Notes

- [11 — Exceptions in Depth](notes/11-Exceptions.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`BankingExceptionHierarchy`](src/main/java/com/javaprep/exceptions/BankingExceptionHierarchy.java) | `mvn -q -pl 06-exceptions exec:java -Dexec.mainClass=com.javaprep.exceptions.BankingExceptionHierarchy` |
| [`ExceptionsDemo`](src/main/java/com/javaprep/exceptions/ExceptionsDemo.java) | `mvn -q -pl 06-exceptions exec:java -Dexec.mainClass=com.javaprep.exceptions.ExceptionsDemo` |
| [`TryWithResourcesDesugared`](src/main/java/com/javaprep/exceptions/TryWithResourcesDesugared.java) | `mvn -q -pl 06-exceptions exec:java -Dexec.mainClass=com.javaprep.exceptions.TryWithResourcesDesugared` |

## Tests

`mvn -pl 06-exceptions test` runs: `ExceptionsTest`

⬅️ [All modules](../README.md)

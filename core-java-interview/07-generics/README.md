# 07-generics

**Level 2 · 2–5 yrs** — Type erasure, bridge methods, invariance, wildcards and PECS, bounds, raw types, heap pollution, inference, type tokens.

## Notes

- [12 — Generics in Depth: Erasure, Bounds, Wildcards, Bridge Methods](notes/12-Generics.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`GenericsDemo`](src/main/java/com/javaprep/generics/GenericsDemo.java) | `mvn -q -pl 07-generics exec:java -Dexec.mainClass=com.javaprep.generics.GenericsDemo` |
| [`TypeSafeContainers`](src/main/java/com/javaprep/generics/TypeSafeContainers.java) | `mvn -q -pl 07-generics exec:java -Dexec.mainClass=com.javaprep.generics.TypeSafeContainers` |

## Tests

`mvn -pl 07-generics test` runs: `GenericsTest`

⬅️ [All modules](../README.md)

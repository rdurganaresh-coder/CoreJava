# 05-wrappers-numbers

**Level 1 · 0–2 yrs** — Autoboxing, caches, unboxing NPEs, equality traps, parsing, BigDecimal/BigInteger.

## Notes

- [10 — Wrapper Classes, Autoboxing, Caches and Their Traps](notes/10-Wrapper-Classes-Autoboxing.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`MyBigInteger`](src/main/java/com/javaprep/wrappersnumbers/MyBigInteger.java) | `mvn -q -pl 05-wrappers-numbers exec:java -Dexec.mainClass=com.javaprep.wrappersnumbers.MyBigInteger` |
| [`WrappersDemo`](src/main/java/com/javaprep/wrappersnumbers/WrappersDemo.java) | `mvn -q -pl 05-wrappers-numbers exec:java -Dexec.mainClass=com.javaprep.wrappersnumbers.WrappersDemo` |

## Tests

`mvn -pl 05-wrappers-numbers test` runs: `MyBigIntegerTest`

⬅️ [All modules](../README.md)

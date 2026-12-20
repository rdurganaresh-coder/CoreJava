# 01-jvm-internals

**Level 1 · 0–2 yrs** — JDK/JRE/JVM, class-file format, runtime data areas, interpreter + JIT tiers, object layout, tools.

## Notes

- [01 — JDK, JRE, JVM and How Java Code Runs](notes/01-JVM-JDK-JRE-Architecture.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`JvmInfoDemo`](src/main/java/com/javaprep/jvminternals/JvmInfoDemo.java) | `mvn -q -pl 01-jvm-internals exec:java -Dexec.mainClass=com.javaprep.jvminternals.JvmInfoDemo` |
| [`MyMiniJVM`](src/main/java/com/javaprep/jvminternals/MyMiniJVM.java) | `mvn -q -pl 01-jvm-internals exec:java -Dexec.mainClass=com.javaprep.jvminternals.MyMiniJVM` |

## Tests

`mvn -pl 01-jvm-internals test` runs: `MyMiniJVMTest`

⬅️ [All modules](../README.md)

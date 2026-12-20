# 13-memory-gc-classloading

**Level 3 · 5–8 yrs** — GC algorithms, generational heap, G1/ZGC/Shenandoah, reference types, Cleaner, memory leaks, OOM types, tuning, class loading, JPMS.

## Notes

- [23 — Memory Management, Garbage Collection, References, Leaks, Tuning](notes/23-Memory-Management-GC.md)
- [24 — Class Loading and the Module System (JPMS)](notes/24-ClassLoading-Modules.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`ClassLoadingDemo`](src/main/java/com/javaprep/memorygcclassloading/ClassLoadingDemo.java) | `mvn -q -pl 13-memory-gc-classloading exec:java -Dexec.mainClass=com.javaprep.memorygcclassloading.ClassLoadingDemo` |
| [`MemoryLeaksDemo`](src/main/java/com/javaprep/memorygcclassloading/MemoryLeaksDemo.java) | `mvn -q -pl 13-memory-gc-classloading exec:java -Dexec.mainClass=com.javaprep.memorygcclassloading.MemoryLeaksDemo` |
| [`MyClassLoader`](src/main/java/com/javaprep/memorygcclassloading/MyClassLoader.java) | `mvn -q -pl 13-memory-gc-classloading exec:java -Dexec.mainClass=com.javaprep.memorygcclassloading.MyClassLoader` |
| [`MyMiniGC`](src/main/java/com/javaprep/memorygcclassloading/MyMiniGC.java) | `mvn -q -pl 13-memory-gc-classloading exec:java -Dexec.mainClass=com.javaprep.memorygcclassloading.MyMiniGC` |
| [`ReferencesGcDemo`](src/main/java/com/javaprep/memorygcclassloading/ReferencesGcDemo.java) | `mvn -q -pl 13-memory-gc-classloading exec:java -Dexec.mainClass=com.javaprep.memorygcclassloading.ReferencesGcDemo` |

## Tests

`mvn -pl 13-memory-gc-classloading test` runs: `MyMiniGCTest`

⬅️ [All modules](../README.md)

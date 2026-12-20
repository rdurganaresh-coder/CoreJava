# 10-io-nio-serialization

**Level 2 · 2–5 yrs** — java.io decorators, NIO.2 Files/Path, ByteBuffer/FileChannel/memory-mapped files, serialization internals, hooks, security filters.

## Notes

- [19 — I/O and NIO.2: Streams, Readers, Files, Channels, Buffers](notes/19-IO-NIO.md)
- [20 — Java Serialization: How It Works, Customisation, Pitfalls, Security](notes/20-Serialization.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`FileProblems`](src/main/java/com/javaprep/ionioserialization/FileProblems.java) | `mvn -q -pl 10-io-nio-serialization exec:java -Dexec.mainClass=com.javaprep.ionioserialization.FileProblems` |
| [`IoNioDemo`](src/main/java/com/javaprep/ionioserialization/IoNioDemo.java) | `mvn -q -pl 10-io-nio-serialization exec:java -Dexec.mainClass=com.javaprep.ionioserialization.IoNioDemo` |
| [`SerializationDemo`](src/main/java/com/javaprep/ionioserialization/SerializationDemo.java) | `mvn -q -pl 10-io-nio-serialization exec:java -Dexec.mainClass=com.javaprep.ionioserialization.SerializationDemo` |

## Tests

`mvn -pl 10-io-nio-serialization test` runs: `IoTest`

⬅️ [All modules](../README.md)

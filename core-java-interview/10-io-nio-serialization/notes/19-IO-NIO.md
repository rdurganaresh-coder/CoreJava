# 19 — I/O and NIO.2: Streams, Readers, Files, Channels, Buffers

## 1. The classic `java.io` hierarchy

```
            BYTES                                         CHARACTERS
  InputStream            OutputStream           Reader                 Writer
  ├ FileInputStream      ├ FileOutputStream     ├ InputStreamReader    ├ OutputStreamWriter   (bridges bytes ↔ chars with a Charset)
  ├ ByteArrayInputStream ├ ByteArrayOutputStream│  └ FileReader        │  └ FileWriter
  ├ FilterInputStream    ├ FilterOutputStream   ├ BufferedReader       ├ BufferedWriter
  │  ├ BufferedInputStream │ ├ BufferedOutputStream├ StringReader      ├ StringWriter
  │  ├ DataInputStream   │  ├ DataOutputStream   ├ CharArrayReader     ├ PrintWriter
  │  └ PushbackInputStream │└ PrintStream (System.out)                 └ CharArrayWriter
  ├ ObjectInputStream    ├ ObjectOutputStream
  └ PipedInputStream, SequenceInputStream …
```
* Bytes for binary data (images, serialized objects); characters for text, always with an **explicit charset** (`StandardCharsets.UTF_8`). `FileReader` and `FileWriter` used the platform default before JDK 18; since JDK 18 (JEP 400) the default charset is UTF-8 everywhere.
* It's the **Decorator pattern**: `new BufferedReader(new InputStreamReader(new FileInputStream(f), UTF_8))`. Each layer adds a feature (buffering, decoding, primitives).
* **Buffering matters**: an unbuffered `FileInputStream.read()` is a system call per byte. `BufferedInputStream` uses an 8 KB buffer. The demo measures the difference.
* Always close (try-with-resources). Closing the outermost wrapper closes the inner streams.
* `InputStream` methods: `read()`, `read(byte[])`, `read(b, off, len)`, `readAllBytes()` (9), `readNBytes(n)` (11), `transferTo(out)` (9), `skip`, `skipNBytes` (12), `available`, `mark`/`reset`, `close`, `InputStream.nullInputStream()` (11).

## 2. NIO.2 (`java.nio.file`, Java 7): use this for files

```java
Path p = Path.of("data", "in.txt");                     // Paths.get(...) before Java 11
Files.writeString(p, "hello\nworld", UTF_8);              // 11
String all = Files.readString(p);                         // 11
List<String> lines = Files.readAllLines(p);               // everything in memory
try (Stream<String> s = Files.lines(p)) { … }             // lazy, must close
try (BufferedReader r = Files.newBufferedReader(p)) { … }
Files.write(p, bytes, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE);     // atomic rename on the same filesystem
Files.delete(p); Files.deleteIfExists(p);
Files.createDirectories(dir); Files.createTempFile("pre", ".tmp");
Files.exists, isDirectory, isRegularFile, size, getLastModifiedTime, isReadable, probeContentType
Files.list(dir) (one level), Files.walk(dir[, depth]), Files.find(dir, depth, matcher), Files.walkFileTree(dir, visitor)
Files.mismatch(a, b) (12)
```
`Path` methods: `resolve`, `resolveSibling`, `relativize`, `normalize` (removes `.` and `..`), `toAbsolutePath`, `toRealPath` (resolves symlinks), `getFileName`, `getParent`, `getRoot`, `getNameCount`, `startsWith`, `toFile()`, `toUri()`.

Why NIO.2 over `java.io.File`: real exceptions (`File.delete()` just returns false), symbolic links, file attributes and permissions, atomic moves, the `WatchService`, pluggable file systems (zip files via `FileSystems.newFileSystem`), and stream-based directory walking.

**Path traversal (security):** when a user supplies a file name, `base.resolve(name).normalize()` must still `startsWith(base)`; otherwise `../../etc/passwd` escapes.

## 3. Channels and buffers (`java.nio`)
```
ByteBuffer  capacity = 8
 ┌──┬──┬──┬──┬──┬──┬──┬──┐
 │h │e │l │l │o │  │  │  │      after put("hello"):  position=5, limit=8
 └──┴──┴──┴──┴──┴──┴──┴──┘
 flip()   → limit=5, position=0   (switch from writing to reading)
 get()×5  → position=5
 clear()  → position=0, limit=8   (data not erased, just "forgotten")
 compact()→ copies unread bytes to the start, ready to write again
```
Invariant: `0 ≤ mark ≤ position ≤ limit ≤ capacity`.

* `ByteBuffer.allocate(n)` is a heap buffer (a `byte[]`). `allocateDirect(n)` is off-heap: the OS can do I/O directly into it without an extra copy. It's expensive to allocate and released only when the buffer object is collected (watch `MaxDirectMemorySize`).
* `FileChannel`: `read`/`write` with buffers, `position`, `transferTo`/`transferFrom` (zero-copy `sendfile` on Linux), `map()` → `MappedByteBuffer` (memory-mapped files: the OS page cache *is* your buffer; great for huge files), `lock()`/`tryLock()` for file locks between processes, `force()` (fsync).
* Non-blocking network I/O: `Selector` + `SocketChannel.configureBlocking(false)` + `SelectionKey` (`OP_ACCEPT`, `OP_READ`, `OP_WRITE`): one thread multiplexing thousands of connections. That's how Netty, Tomcat NIO and Jetty work. With virtual threads (JDK 21), simple blocking socket code scales similarly for most applications.
* The FFM API (final in JDK 22, JEP 454) offers `MemorySegment`/`Arena` for safe off-heap memory and native calls, replacing many uses of direct buffers, `Unsafe` and JNI.

## 4. `WatchService`
```java
WatchService ws = FileSystems.getDefault().newWatchService();
dir.register(ws, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE);
WatchKey key = ws.take();                     // blocks
for (WatchEvent<?> ev : key.pollEvents()) …   // context() is the relative Path
key.reset();                                  // must reset, or no more events arrive
```

## 5. Console, Scanner and standard streams
* `System.in` (InputStream), `System.out` and `System.err` (PrintStream), reassignable with `System.setOut`.
* `Scanner` is convenient for parsing tokens (`nextInt`, `nextLine`; mixing them leaves the newline behind, a classic trap) but slow for large input: competitive programmers use `BufferedReader` + `StringTokenizer`, or `DataInputStream` with a custom parser.
* `System.console()` reads passwords without echo (`readPassword()` returns a `char[]`); it's null when there's no terminal.

## 6. Interview questions
1. **Byte streams vs character streams?** Raw 8-bit data vs text decoded with a charset; use Reader/Writer for text.
2. **Why wrap with BufferedReader?** It reduces system calls by reading blocks (and gives `readLine`/`lines`).
3. **`Files.readAllLines` vs `Files.lines`?** Eager (all in memory) vs lazy stream (needs closing).
4. **What is `flip()`?** It switches a buffer from writing to reading: limit = position, position = 0.
5. **Direct vs heap ByteBuffer?** Off-heap, no copy for native I/O, costly to allocate; vs a `byte[]` on the heap, cheap but copied during I/O.
6. **What does a memory-mapped file give you?** File contents accessed like memory through the OS page cache; no read calls; good for huge files and IPC.
7. **How do you read a 10 GB file?** Stream it: `Files.lines` or `BufferedReader` line by line, or a `FileChannel` with a fixed buffer, or `map()` in chunks. Never `readAllBytes`.
8. **What is the Decorator pattern in java.io?** Filter streams wrap other streams to add behaviour while keeping the same interface.

▶ Run: [`IoNioDemo`](../src/main/java/com/javaprep/ionioserialization/IoNioDemo.java) · [`FileProblems`](../src/main/java/com/javaprep/ionioserialization/FileProblems.java)

➡️ Next: [20 — Serialization](20-Serialization.md)

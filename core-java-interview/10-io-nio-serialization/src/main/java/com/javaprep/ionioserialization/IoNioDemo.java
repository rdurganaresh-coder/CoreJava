package com.javaprep.ionioserialization;

import com.javaprep.common.Check;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** java.io decorators and buffering, NIO.2 Files/Path, ByteBuffer mechanics, FileChannel, memory-mapped files. */
public class IoNioDemo {

    public static void main(String[] args) throws IOException {
        Path dir = Files.createTempDirectory("io-demo");
        try {
            run(dir);
        } finally {
            try (Stream<Path> s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
        Check.summary();
    }

    static void run(Path dir) throws IOException {
        Check.section("1. NIO.2 Files basics");
        Path file = dir.resolve("notes.txt");
        Files.writeString(file, "alpha\nbeta\ngamma\n", StandardCharsets.UTF_8);
        Check.eq("readString", Files.readString(file), "alpha\nbeta\ngamma\n");
        Check.eq("readAllLines", Files.readAllLines(file), List.of("alpha", "beta", "gamma"));
        try (Stream<String> lines = Files.lines(file)) {
            Check.eq("lines() is lazy; filter + count", lines.filter(l -> l.contains("a")).count(), 3L);
        }
        Files.writeString(file, "delta\n", StandardOpenOption.APPEND);
        Check.eq("APPEND option", Files.readAllLines(file).size(), 4);
        Check.eq("size in bytes", Files.size(file), 23L);
        Path copy = Files.copy(file, dir.resolve("copy.txt"), StandardCopyOption.REPLACE_EXISTING);
        Check.eq("copy + mismatch (-1 = identical)", Files.mismatch(file, copy), -1L);
        Path moved = Files.move(copy, dir.resolve("sub-moved.txt"), StandardCopyOption.ATOMIC_MOVE);
        Check.eq("move: old gone, new exists", Files.exists(copy) + "/" + Files.exists(moved), "false/true");
        Check.throwsEx("Files.delete on a missing file throws (File.delete just returns false)", NoSuchFileException.class, () -> { Files.delete(copy); return null; });
        Check.eq("deleteIfExists on missing", Files.deleteIfExists(copy), false);

        Check.section("2. Path operations");
        Path base = Path.of("/srv/app");
        Check.eq("resolve", base.resolve("logs/a.log").toString(), "/srv/app/logs/a.log");
        Check.eq("normalize removes . and ..", Path.of("/srv/app/./logs/../conf").normalize().toString(), "/srv/app/conf");
        Check.eq("relativize", base.relativize(Path.of("/srv/app/logs/a.log")).toString(), "logs/a.log");
        Check.eq("getFileName / getParent / getNameCount", base.getFileName() + "," + base.getParent() + "," + base.getNameCount(), "app,/srv,2");
        Path attack = base.resolve("../../etc/passwd").normalize();
        Check.eq("path traversal check: still under base?", attack.startsWith(base), false);

        Check.section("3. Walking a directory tree");
        Files.createDirectories(dir.resolve("a/b"));
        Files.writeString(dir.resolve("a/one.java"), "class One {}");
        Files.writeString(dir.resolve("a/b/two.java"), "class Two {}");
        try (Stream<Path> s = Files.walk(dir)) {
            Check.eq("Files.walk + filter *.java", s.filter(p -> p.toString().endsWith(".java")).map(p -> p.getFileName().toString()).sorted().toList(), List.of("one.java", "two.java"));
        }
        int[] dirs = {0};
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) { dirs[0]++; return FileVisitResult.CONTINUE; }
        });
        Check.eq("walkFileTree visited directories", dirs[0], 3);

        Check.section("4. Decorators: Data streams over byte arrays");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) { out.writeInt(42); out.writeDouble(3.5); out.writeUTF("héllo"); }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            Check.eq("read back int/double/UTF in the same order", in.readInt() + "," + in.readDouble() + "," + in.readUTF(), "42,3.5,héllo");
        }
        Check.eq("bytes written (4 + 8 + 2-byte length + 6)", bytes.size(), 20);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new ByteArrayInputStream("x\ny".getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8))) {
            Check.eq("BufferedReader(InputStreamReader(...)).lines()", r.lines().toList(), List.of("x", "y"));
        }
        StringWriter sw = new StringWriter();
        try (PrintWriter pw = new PrintWriter(sw)) { pw.printf("%s=%d", "k", 7); }
        Check.eq("PrintWriter over StringWriter", sw.toString(), "k=7");
        Check.eq("UTF-8 vs ISO-8859-1 byte length of \"é\"", "é".getBytes(StandardCharsets.UTF_8).length + " vs " + "é".getBytes(StandardCharsets.ISO_8859_1).length, "2 vs 1");
        Check.eq("default charset (UTF-8 since JDK 18)", java.nio.charset.Charset.defaultCharset().name(), "UTF-8");

        Check.section("5. Buffering: system calls per byte vs per 8 KB");
        Path big = dir.resolve("big.bin");
        Files.write(big, new byte[300_000]);
        long t0 = System.nanoTime();
        try (InputStream in = new FileInputStream(big.toFile())) { while (in.read() != -1) { } }
        long unbuffered = System.nanoTime() - t0;
        t0 = System.nanoTime();
        try (InputStream in = new BufferedInputStream(new FileInputStream(big.toFile()))) { while (in.read() != -1) { } }
        long buffered = System.nanoTime() - t0;
        Check.show("read() byte-by-byte 300 KB: unbuffered vs buffered (ms)", unbuffered / 1_000_000 + " vs " + buffered / 1_000_000);
        Check.that("buffered is faster", buffered < unbuffered);

        Check.section("6. ByteBuffer: position, limit, flip, compact");
        ByteBuffer buf = ByteBuffer.allocate(8);
        buf.put("hello".getBytes(StandardCharsets.US_ASCII));
        Check.eq("after put(5): position/limit", buf.position() + "/" + buf.limit(), "5/8");
        buf.flip();
        Check.eq("after flip(): position/limit", buf.position() + "/" + buf.limit(), "0/5");
        byte[] two = new byte[2];
        buf.get(two);
        Check.eq("read 2 bytes", new String(two, StandardCharsets.US_ASCII), "he");
        buf.compact();
        Check.eq("compact(): unread 'llo' moved to start, position=3", buf.position() + " first=" + (char) buf.get(0), "3 first=l");
        buf.clear();
        Check.eq("clear(): position/limit", buf.position() + "/" + buf.limit(), "0/8");
        Check.eq("allocateDirect is off-heap", ByteBuffer.allocateDirect(16).isDirect(), true);
        Check.throwsEx("put past the limit", java.nio.BufferOverflowException.class, () -> ByteBuffer.allocate(2).put(new byte[3]));

        Check.section("7. FileChannel and memory-mapped files");
        Path data = dir.resolve("data.bin");
        try (FileChannel ch = FileChannel.open(data, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            ByteBuffer w = ByteBuffer.allocate(16).putLong(123456789L).putLong(987654321L).flip();
            ch.write(w);
            MappedByteBuffer mapped = ch.map(FileChannel.MapMode.READ_WRITE, 0, 16);
            Check.eq("read longs through the mapping", mapped.getLong(0) + "," + mapped.getLong(8), "123456789,987654321");
            mapped.putLong(0, 42L);                                  // write through memory
            mapped.force();
        }
        try (FileChannel ch = FileChannel.open(data, StandardOpenOption.READ)) {
            ByteBuffer r = ByteBuffer.allocate(8);
            ch.read(r);
            Check.eq("change made via the mapping is in the file", r.flip().getLong(), 42L);
            Path dst = dir.resolve("data-copy.bin");
            try (FileChannel out = FileChannel.open(dst, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                ch.transferTo(0, ch.size(), out);                     // zero-copy where the OS supports it
            }
            Check.eq("transferTo copied all bytes", Files.size(dst), 16L);
        }
    }
}

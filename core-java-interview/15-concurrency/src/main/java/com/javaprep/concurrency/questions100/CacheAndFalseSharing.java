package com.javaprep.concurrency.questions100;

import com.javaprep.common.Check;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 100-Java-Concurrency-questions (Artem Prigoda): CPU cache sizes and false sharing.
 *
 * <p>Ported from {@code cache-size} (L1CacheSize, L2CacheSize, ExperimentalCacheSizes) and
 * {@code false-sharing} (FalseSharingBenchmark, Point, ContentedPoint). The originals were JMH benchmarks;
 * this project has no JMH dependency, so the experiments are plain timed loops whose numbers are printed
 * with {@code Check.show} (machine dependent), while the correctness of each experiment is checked.
 *
 * <p>Fixed:
 * <ul>
 *   <li>L2CacheSize assumed {@code /sys/.../cache/index2} is the L2 cache. The index order is not guaranteed,
 *       so every {@code index*} directory is read and matched by its {@code level} and {@code type}.</li>
 *   <li>Both programs threw on non-Linux systems (there is no /sys on Windows or macOS). Now they report "not available".</li>
 *   <li>ExperimentalCacheSizes timed a selection sort, whose O(n²) compute swamps any cache effect.
 *       The port measures what matters: the cost of random reads as the working set grows past each cache level.</li>
 *   <li>ContentedPoint used {@code sun.misc.Contended}, which was removed in Java 9 and is ignored for
 *       application classes without {@code -XX:-RestrictContended}. The port pads fields by hand, which always works.</li>
 * </ul>
 */
public class CacheAndFalseSharing {

    /** One cache level read from /sys/devices/system/cpu/cpu0/cache/index*: e.g. "L1 Data 48K". */
    record CacheInfo(int level, String type, String size) { }

    static List<CacheInfo> readLinuxCaches() {
        Path base = Path.of("/sys/devices/system/cpu/cpu0/cache");
        List<CacheInfo> caches = new ArrayList<>();
        if (!Files.isDirectory(base)) return caches;
        try (Stream<Path> dirs = Files.list(base)) {
            for (Path dir : dirs.filter(p -> p.getFileName().toString().startsWith("index")).sorted().toList()) {
                caches.add(new CacheInfo(Integer.parseInt(read(dir.resolve("level"))), read(dir.resolve("type")), read(dir.resolve("size"))));
            }
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
        return caches;
    }

    private static String read(Path p) throws IOException { return Files.readString(p).trim(); }

    // ---------------------------------- false sharing ----------------------------------

    /** Point from the original: x and y are adjacent, so they share one 64-byte cache line. */
    static final class Point { volatile long x; volatile long y; }

    /** The fix: 7 longs (56 bytes) of padding push y onto a different cache line than x. */
    @SuppressWarnings("unused")
    static final class PaddedPoint { volatile long x; long p1, p2, p3, p4, p5, p6, p7; volatile long y; }

    interface Pair { void incX(); void incY(); long x(); long y(); }

    /** Two threads: one writes x, the other writes y, each {@code n} times. Returns elapsed ms. */
    static long race(Pair pair, int n) throws InterruptedException {
        Thread a = new Thread(() -> { for (int i = 0; i < n; i++) pair.incX(); });
        Thread b = new Thread(() -> { for (int i = 0; i < n; i++) pair.incY(); });
        long t0 = System.nanoTime();
        a.start(); b.start(); a.join(); b.join();
        return (System.nanoTime() - t0) / 1_000_000;
    }

    static Pair adjacent() {
        Point p = new Point();
        return new Pair() {
            public void incX() { p.x++; }                              // single writer per field, so ++ on volatile is safe here
            public void incY() { p.y++; }
            public long x() { return p.x; }
            public long y() { return p.y; }
        };
    }

    static Pair padded() {
        PaddedPoint p = new PaddedPoint();
        return new Pair() {
            public void incX() { p.x++; }
            public void incY() { p.y++; }
            public long x() { return p.x; }
            public long y() { return p.y; }
        };
    }

    // ---------------------------------- working-set experiment ----------------------------------

    /** next[i] = the slot after i in one random cycle through all n slots (Sattolo's algorithm). */
    static int[] cycle(int n) {
        int[] order = new int[n], next = new int[n];
        for (int i = 0; i < n; i++) order[i] = i;
        java.util.Random r = new java.util.Random(42);
        for (int i = n - 1; i > 0; i--) { int j = r.nextInt(i); int t = order[i]; order[i] = order[j]; order[j] = t; }
        for (int i = 0; i < n; i++) next[order[i]] = order[(i + 1) % n];
        return next;
    }

    /** Average ns per dependent random read over an int[] of {@code kib} KiB (a pointer-chasing walk). */
    static double nsPerRead(int kib, int reads) {
        int n = kib * 1024 / Integer.BYTES;
        int[] next = cycle(n);
        int p = 0;
        for (int i = 0; i < reads; i++) p = next[p];                   // warm-up
        long t0 = System.nanoTime();
        for (int i = 0; i < reads; i++) p = next[p];                   // each read depends on the previous one
        long ns = System.nanoTime() - t0;
        if (p < 0) System.out.print("");                               // keep p alive so the JIT can't drop the loop
        return (double) ns / reads;
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Cache sizes from /sys (L1CacheSize, L2CacheSize)");
        List<CacheInfo> caches = readLinuxCaches();
        if (caches.isEmpty()) {
            Check.show("cache info", "not available on " + System.getProperty("os.name") + " (Linux /sys only)");
        } else {
            caches.forEach(c -> Check.show("L" + c.level() + " " + c.type(), c.size()));
            Check.eq("an L1 Data cache is reported", caches.stream().anyMatch(c -> c.level() == 1 && c.type().equalsIgnoreCase("Data")), true);
        }

        Check.section("2. Working set vs cache (ExperimentalCacheSizes, redone)");
        for (int kib : new int[]{16, 256, 4096, 65536}) {
            Check.show("random dependent reads, " + kib + " KiB array", String.format("%.1f ns/read", nsPerRead(kib, 3_000_000)));
        }
        // Expect roughly: fits in L1 → ~1 ns, L2 → ~3-5 ns, L3 → ~10-20 ns, main memory → 50-100 ns.
        Check.eq("the walk visits every slot exactly once per cycle (Sattolo)", visitsAll(1024), true);

        Check.section("3. False sharing (FalseSharingBenchmark, Point vs padded)");
        int n = 50_000_000;
        Pair shared = adjacent(), separate = padded();
        long sharedMs = race(shared, n), paddedMs = race(separate, n);
        Check.eq("adjacent fields: both counters correct", shared.x() + shared.y(), 2L * n);
        Check.eq("padded fields: both counters correct", separate.x() + separate.y(), 2L * n);
        Check.show("x and y on ONE cache line", sharedMs + " ms");
        Check.show("x and y on SEPARATE cache lines", paddedMs + " ms");
        // On a multi-core machine the padded version is typically several times faster: each write to x
        // invalidates the other core's copy of the line holding y. Results here depend on the machine.
        Check.summary();
    }

    static boolean visitsAll(int kib) {
        int n = kib * 1024 / Integer.BYTES;
        int[] next = cycle(n);
        boolean[] seen = new boolean[n];
        int p = 0;
        for (int i = 0; i < n; i++) { if (seen[p]) return false; seen[p] = true; p = next[p]; }
        return p == 0;
    }
}

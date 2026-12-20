package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * Parallel matrix multiplication three ways — each row of C is independent, so the work is embarrassingly parallel:
 *   sequential triple loop (i-k-j order for cache friendliness)
 *   parallel IntStream over rows
 *   fixed thread pool, one task per BLOCK of rows (coarse-grained tasks beat one-task-per-cell)
 * Results must be identical.
 */
public class ParallelMatrixMultiply {
    static double[][] random(int n, long seed) { Random r = new Random(seed); double[][] m = new double[n][n]; for (double[] row : m) for (int j = 0; j < n; j++) row[j] = r.nextInt(10); return m; }

    static void multiplyRow(double[][] a, double[][] b, double[][] c, int i) {
        int n = b.length, m = b[0].length;
        double[] ci = c[i];
        for (int k = 0; k < n; k++) { double aik = a[i][k]; double[] bk = b[k]; for (int j = 0; j < m; j++) ci[j] += aik * bk[j]; }
    }
    static double[][] sequential(double[][] a, double[][] b) { double[][] c = new double[a.length][b[0].length]; for (int i = 0; i < a.length; i++) multiplyRow(a, b, c, i); return c; }
    static double[][] parallelStream(double[][] a, double[][] b) { double[][] c = new double[a.length][b[0].length]; IntStream.range(0, a.length).parallel().forEach(i -> multiplyRow(a, b, c, i)); return c; }
    static double[][] blockedPool(double[][] a, double[][] b, int threads) throws Exception {
        double[][] c = new double[a.length][b[0].length];
        int block = (a.length + threads - 1) / threads;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> fs = new ArrayList<>();
            for (int start = 0; start < a.length; start += block) {
                final int s = start, e = Math.min(a.length, start + block);
                fs.add(pool.submit(() -> { for (int i = s; i < e; i++) multiplyRow(a, b, c, i); }));
            }
            for (Future<?> f : fs) f.get();                        // also surfaces exceptions
        }
        return c;
    }

    public static void main(String[] args) throws Exception {
        int n = 400;
        double[][] a = random(n, 1), b = random(n, 2);
        long t0 = System.nanoTime(); double[][] s = sequential(a, b); long ts = (System.nanoTime() - t0) / 1_000_000;
        t0 = System.nanoTime(); double[][] p = parallelStream(a, b); long tp = (System.nanoTime() - t0) / 1_000_000;
        int threads = Runtime.getRuntime().availableProcessors();
        t0 = System.nanoTime(); double[][] q = blockedPool(a, b, threads); long tq = (System.nanoTime() - t0) / 1_000_000;
        boolean ok = Arrays.deepEquals(s, p) && Arrays.deepEquals(s, q);
        System.out.printf("%dx%d: sequential %d ms | parallel stream %d ms | %d-thread blocked pool %d ms | identical %s%n", n, n, ts, tp, threads, tq, ok ? "✔" : "✘");
        if (!ok) throw new AssertionError();
    }
}

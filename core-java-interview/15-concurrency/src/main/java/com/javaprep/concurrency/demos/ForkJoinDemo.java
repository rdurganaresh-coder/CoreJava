package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;

/**
 * Fork/Join: RecursiveTask (sum), RecursiveAction (in-place transform), the fork-compute-join idiom,
 * threshold effect, work-stealing statistics, commonPool, parallel streams (good vs racy), custom pool.
 * Run: java ForkJoinDemo.java
 */
public class ForkJoinDemo {
    static void p(String label, Object value) { System.out.printf("%-54s %s%n", label, value); }

    static class SumTask extends RecursiveTask<Long> {
        final long[] a; final int lo, hi, threshold;
        SumTask(long[] a, int lo, int hi, int threshold) { this.a = a; this.lo = lo; this.hi = hi; this.threshold = threshold; }
        @Override protected Long compute() {
            if (hi - lo <= threshold) { long s = 0; for (int i = lo; i < hi; i++) s += a[i]; return s; }
            int mid = (lo + hi) >>> 1;
            SumTask left = new SumTask(a, lo, mid, threshold), right = new SumTask(a, mid, hi, threshold);
            left.fork();                              // may be stolen by an idle worker
            long r = right.compute();                 // work on the other half ourselves
            return left.join() + r;
        }
    }

    static class SquareAction extends RecursiveAction {
        final double[] a; final int lo, hi;
        SquareAction(double[] a, int lo, int hi) { this.a = a; this.lo = lo; this.hi = hi; }
        @Override protected void compute() {
            if (hi - lo <= 5_000) { for (int i = lo; i < hi; i++) a[i] = a[i] * a[i]; return; }
            int mid = (lo + hi) >>> 1;
            invokeAll(new SquareAction(a, lo, mid), new SquareAction(a, mid, hi));
        }
    }

    public static void main(String[] args) throws Exception {
        long[] data = LongStream.rangeClosed(1, 20_000_000).toArray();
        long expected = 20_000_000L * 20_000_001L / 2;

        System.out.println("===== RecursiveTask sum of 1..20M =====");
        long t0 = System.nanoTime(); long seq = 0; for (long v : data) seq += v; long tSeq = ms(t0);
        ForkJoinPool pool = new ForkJoinPool();
        t0 = System.nanoTime(); long par = pool.invoke(new SumTask(data, 0, data.length, 50_000)); long tPar = ms(t0);
        p("sequential loop", seq + " in " + tSeq + " ms");
        p("ForkJoin (threshold 50k) parallelism=" + pool.getParallelism(), par + " in " + tPar + " ms " + (par == expected ? "✔" : "✘"));
        p("steal count (tasks taken from other workers' deques)", pool.getStealCount());
        p("(a plain sum is memory-bound; on few cores the split", "overhead can exceed the gain. Speed-up grows with cores and per-element cost)");

        System.out.println("\n===== Threshold matters =====");
        for (int th : new int[]{100, 10_000, 1_000_000}) {
            ForkJoinPool fj = new ForkJoinPool();
            t0 = System.nanoTime(); fj.invoke(new SumTask(data, 0, data.length, th));
            p("threshold " + th, ms(t0) + " ms, tasks ≈ " + (data.length / th) + ", steals=" + fj.getStealCount());
            fj.shutdown();
        }

        System.out.println("\n===== RecursiveAction with invokeAll =====");
        double[] vals = new double[100_000]; Arrays.fill(vals, 3.0);
        pool.invoke(new SquareAction(vals, 0, vals.length));
        p("all 3.0 squared → distinct values", Arrays.stream(vals).distinct().boxed().toList());

        System.out.println("\n===== commonPool =====");
        p("commonPool parallelism (cores - 1)", ForkJoinPool.commonPool().getParallelism() + "  (cores=" + Runtime.getRuntime().availableProcessors() + ")");
        p("ForkJoinPool.getCommonPoolParallelism()", ForkJoinPool.getCommonPoolParallelism());

        System.out.println("\n===== Parallel streams =====");
        Set<String> threads = ConcurrentHashMap.newKeySet();
        long count = IntStream.range(0, 2_000_000).parallel().peek(i -> threads.add(Thread.currentThread().getName())).filter(i -> i % 3 == 0).count();
        p("parallel count of multiples of 3", count);
        p("threads used", threads.stream().map(s -> s.replaceAll("\\d+$", "N")).distinct().toList() + " (" + threads.size() + " distinct)");
        List<Integer> racy = new ArrayList<>();
        try { IntStream.range(0, 100_000).parallel().forEach(racy::add); } catch (RuntimeException e) { p("parallel forEach into ArrayList threw", e.getClass().getSimpleName()); }
        p("parallel forEach into ArrayList size (expected 100000)", racy.size() + (racy.size() == 100_000 ? " (lucky)" : " ✘ data race"));
        p("parallel .toList() size", IntStream.range(0, 100_000).parallel().boxed().toList().size() + " ✔");
        p("parallel reduce(0, Integer::sum) over 1..1000", IntStream.rangeClosed(1, 1000).parallel().reduce(0, Integer::sum));
        p("WRONG identity: parallel reduce(10, sum) over 1..1000", IntStream.rangeClosed(1, 1000).parallel().reduce(10, Integer::sum) + "  ← identity added once per chunk!");

        System.out.println("\n===== Run a parallel stream inside a custom pool =====");
        ForkJoinPool custom = new ForkJoinPool(2);
        String names = custom.submit(() -> IntStream.range(0, 50_000).parallel().mapToObj(i -> Thread.currentThread().getName().replaceAll("\\d+$", "N")).distinct().collect(Collectors.joining(","))).get();
        p("threads used inside custom pool", names);
        custom.shutdown(); pool.shutdown();
    }

    static long ms(long t0) { return (System.nanoTime() - t0) / 1_000_000; }
}

package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;

/**
 * Parallel merge sort with Fork/Join (RecursiveAction): split until the slice is small, sort small slices
 * sequentially, merge halves using a shared temp buffer. Verified against Arrays.sort on random data.
 */
public class ParallelMergeSort {
    static final class SortTask extends RecursiveAction {
        static final int THRESHOLD = 8_192;
        final int[] a, tmp; final int lo, hi;
        SortTask(int[] a, int[] tmp, int lo, int hi) { this.a = a; this.tmp = tmp; this.lo = lo; this.hi = hi; }
        @Override protected void compute() {
            if (hi - lo <= THRESHOLD) { Arrays.sort(a, lo, hi); return; }
            int mid = (lo + hi) >>> 1;
            invokeAll(new SortTask(a, tmp, lo, mid), new SortTask(a, tmp, mid, hi));
            merge(mid);
        }
        void merge(int mid) {
            if (a[mid - 1] <= a[mid]) return;                       // already ordered: skip
            System.arraycopy(a, lo, tmp, lo, hi - lo);
            int i = lo, j = mid, k = lo;
            while (i < mid && j < hi) a[k++] = tmp[i] <= tmp[j] ? tmp[i++] : tmp[j++];
            while (i < mid) a[k++] = tmp[i++];
            while (j < hi) a[k++] = tmp[j++];
        }
    }
    static void sort(int[] a) { ForkJoinPool.commonPool().invoke(new SortTask(a, new int[a.length], 0, a.length)); }

    public static void main(String[] args) {
        Random r = new Random(1);
        for (int n : new int[]{0, 1, 10_000, 3_000_000}) {
            int[] data = r.ints(n).toArray(), copy = data.clone(), copy2 = data.clone();
            long t0 = System.nanoTime(); sort(data); long tp = (System.nanoTime() - t0) / 1_000_000;
            t0 = System.nanoTime(); Arrays.sort(copy); long ts = (System.nanoTime() - t0) / 1_000_000;
            t0 = System.nanoTime(); Arrays.parallelSort(copy2); long tps = (System.nanoTime() - t0) / 1_000_000;
            boolean ok = Arrays.equals(data, copy);
            System.out.printf("n=%,10d  fork/join mergesort %4d ms | Arrays.sort %4d ms | Arrays.parallelSort %4d ms  %s%n", n, tp, ts, tps, ok ? "✔ identical" : "✘");
            if (!ok) throw new AssertionError();
        }
    }
}

package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Lock-free data structures from scratch:
 *   TreiberStack      — CAS on top (1986)
 *   MichaelScottQueue — CAS on tail.next, then "swing" tail; any thread HELPS a lagging tail (1996, basis of ConcurrentLinkedQueue)
 *   MyLongAdder       — Striped64 idea: base + cells[], a thread hashes to a cell, re-hashes / grows on contention
 * All are stress-tested with 8 threads: no lost or duplicated elements, exact sums.
 * Run: java MyLockFree.java
 */
public class MyLockFree {

    // ================================================================ Treiber stack
    static final class TreiberStack<E> {
        private static final class Node<E> { final E item; Node<E> next; Node(E i) { item = i; } }
        private final AtomicReference<Node<E>> top = new AtomicReference<>();
        final AtomicLong casFailures = new AtomicLong();
        void push(E e) {
            Node<E> n = new Node<>(e);
            for (;;) { n.next = top.get(); if (top.compareAndSet(n.next, n)) return; casFailures.incrementAndGet(); }
        }
        E pop() {
            for (;;) {
                Node<E> old = top.get();
                if (old == null) return null;
                if (top.compareAndSet(old, old.next)) return old.item;      // GC makes node reuse (ABA) impossible here
                casFailures.incrementAndGet();
            }
        }
    }

    // ================================================================ Michael-Scott queue
    static final class MichaelScottQueue<E> {
        private static final class Node<E> {
            final E item; final AtomicReference<Node<E>> next = new AtomicReference<>();
            Node(E i) { item = i; }
        }
        private final AtomicReference<Node<E>> head, tail;
        final AtomicLong helps = new AtomicLong();
        MichaelScottQueue() { Node<E> dummy = new Node<>(null); head = new AtomicReference<>(dummy); tail = new AtomicReference<>(dummy); }

        void offer(E e) {
            Node<E> n = new Node<>(e);
            for (;;) {
                Node<E> t = tail.get(), next = t.next.get();
                if (t != tail.get()) continue;                               // tail moved: re-read
                if (next == null) {
                    if (t.next.compareAndSet(null, n)) {                     // 1. link the new node (linearization point)
                        tail.compareAndSet(t, n);                            // 2. swing tail (may fail: someone helped)
                        return;
                    }
                } else { tail.compareAndSet(t, next); helps.incrementAndGet(); }   // tail lagging → HELP swing it
            }
        }
        E poll() {
            for (;;) {
                Node<E> h = head.get(), t = tail.get(), first = h.next.get();
                if (h != head.get()) continue;
                if (first == null) return null;                              // empty
                if (h == t) { tail.compareAndSet(t, first); helps.incrementAndGet(); continue; }   // tail lagging
                if (head.compareAndSet(h, first)) return first.item;         // first becomes the new dummy
            }
        }
    }

    // ================================================================ MyLongAdder (Striped64)
    static final class MyLongAdder {
        /** One counter cell, padded so neighbouring cells don't share a cache line (JDK: @Contended). */
        static final class Cell extends AtomicLong {
            long p1, p2, p3, p4, p5, p6, p7;                                // padding
            Cell(long x) { super(x); }
        }
        private final AtomicLong base = new AtomicLong();
        private volatile Cell[] cells;
        private final AtomicBoolean cellsBusy = new AtomicBoolean();      // spin-lock for creating/resizing cells
        private static final ThreadLocal<int[]> PROBE = ThreadLocal.withInitial(() -> new int[]{ThreadLocalRandom.current().nextInt() | 1});
        private static final int NCPU = Runtime.getRuntime().availableProcessors();
        final AtomicInteger resizes = new AtomicInteger();

        void add(long x) {
            Cell[] cs = cells;
            if (cs == null) { long b = base.get(); if (base.compareAndSet(b, b + x)) return; }   // uncontended fast path
            longAccumulate(x);
        }

        private void longAccumulate(long x) {
            int[] probe = PROBE.get();
            boolean collide = false;
            for (;;) {
                Cell[] cs = cells;
                int h = probe[0];
                if (cs != null) {
                    Cell c = cs[h & (cs.length - 1)];
                    if (c == null) {                                            // empty slot → create a cell under the busy lock
                        if (cellsBusy.compareAndSet(false, true)) {
                            try { Cell[] now = cells; int j = h & (now.length - 1); if (now[j] == null) { now[j] = new Cell(x); return; } }
                            finally { cellsBusy.set(false); }
                            continue;
                        }
                        collide = false;
                    } else {
                        long v = c.get();
                        if (c.compareAndSet(v, v + x)) return;                 // the common contended path
                        if (cs.length >= NCPU * 2 || cells != cs) collide = false;   // at max size, or stale array
                        else if (!collide) collide = true;                      // collide once more before growing
                        else if (cellsBusy.compareAndSet(false, true)) {
                            try { if (cells == cs) { cells = Arrays.copyOf(cs, cs.length * 2); resizes.incrementAndGet(); } }   // copy REFERENCES: no value is lost
                            finally { cellsBusy.set(false); }
                            collide = false;
                            continue;
                        }
                    }
                    h ^= h << 13; h ^= h >>> 17; h ^= h << 5;                  // xorshift: move to another cell
                    probe[0] = h;
                } else if (cellsBusy.compareAndSet(false, true)) {             // first contention: create the table
                    try { if (cells == null) { Cell[] n = new Cell[2]; n[h & 1] = new Cell(x); cells = n; return; } }
                    finally { cellsBusy.set(false); }
                } else { long b = base.get(); if (base.compareAndSet(b, b + x)) return; }   // fall back to base
            }
        }
        long sum() {
            long s = base.get();
            Cell[] cs = cells;
            if (cs != null) for (Cell c : cs) if (c != null) s += c.get();
            return s;
        }
        int cellCount() { Cell[] cs = cells; return cs == null ? 0 : cs.length; }
    }

    // ================================================================ tests
    public static void main(String[] args) throws Exception {
        int threads = 8, per = 200_000;

        System.out.println("── Treiber stack: 4 pushers + 4 poppers ──");
        TreiberStack<Integer> stack = new TreiberStack<>();
        LongAdder popped = new LongAdder(), poppedSum = new LongAdder();
        AtomicBoolean pushersDone = new AtomicBoolean();
        List<Thread> ts = new ArrayList<>();
        for (int p = 0; p < 4; p++) { final int base = p * per; ts.add(start(() -> { for (int i = 1; i <= per; i++) stack.push(base + i); })); }
        List<Thread> poppers = new ArrayList<>();
        for (int c = 0; c < 4; c++) poppers.add(start(() -> {
            while (true) { Integer x = stack.pop(); if (x != null) { popped.increment(); poppedSum.add(x); } else if (pushersDone.get()) { if ((x = stack.pop()) == null) return; popped.increment(); poppedSum.add(x); } }
        }));
        for (Thread t : ts) t.join();
        pushersDone.set(true);
        for (Thread t : poppers) t.join();
        long n = 4L * per, expectedSum = n * (n + 1) / 2;
        System.out.printf("  popped %d of %d, sum exact %s, CAS failures (retries) %d%n", popped.sum(), n, ok(popped.sum() == n && poppedSum.sum() == expectedSum), stack.casFailures.get());

        System.out.println("── Michael-Scott queue: 4 producers + 4 consumers, FIFO per producer ──");
        MichaelScottQueue<long[]> q = new MichaelScottQueue<>();
        AtomicBoolean producersDone = new AtomicBoolean();
        AtomicInteger fifoViolations = new AtomicInteger();
        LongAdder consumed = new LongAdder();
        ts.clear();
        for (int p = 0; p < 4; p++) { final int id = p; ts.add(start(() -> { for (int i = 0; i < per; i++) q.offer(new long[]{id, i}); })); }
        List<Thread> consumers = new ArrayList<>();
        for (int c = 0; c < 4; c++) consumers.add(start(() -> {
            long[] lastSeen = {-1, -1, -1, -1};
            while (true) {
                long[] x = q.poll();
                if (x == null) { if (producersDone.get() && (x = q.poll()) == null) return; if (x == null) continue; }
                if (x[1] <= lastSeen[(int) x[0]]) fifoViolations.incrementAndGet();   // each producer's items must arrive in order
                lastSeen[(int) x[0]] = x[1];
                consumed.increment();
            }
        }));
        for (Thread t : ts) t.join();
        producersDone.set(true);
        for (Thread t : consumers) t.join();
        System.out.printf("  consumed %d of %d %s, per-producer FIFO violations %d %s, tail-helping CASes %d%n", consumed.sum(), 4L * per, ok(consumed.sum() == 4L * per), fifoViolations.get(), ok(fifoViolations.get() == 0), q.helps.get());

        System.out.println("── MyLongAdder vs AtomicLong vs LongAdder (8 threads × 2M increments) ──");
        MyLongAdder mine = new MyLongAdder();
        AtomicLong atomic = new AtomicLong();
        LongAdder jdk = new LongAdder();
        long tMine = time(threads, () -> { for (int i = 0; i < 2_000_000; i++) mine.add(1); });
        long tAtomic = time(threads, () -> { for (int i = 0; i < 2_000_000; i++) atomic.incrementAndGet(); });
        long tJdk = time(threads, () -> { for (int i = 0; i < 2_000_000; i++) jdk.increment(); });
        System.out.printf("  MyLongAdder sum=%d %s (%d cells, %d resizes) %d ms | AtomicLong %d ms | JDK LongAdder %d ms%n", mine.sum(), ok(mine.sum() == 16_000_000L), mine.cellCount(), mine.resizes.get(), tMine, tAtomic, tJdk);
        if (failures > 0) throw new AssertionError(failures + " failures");
    }

    static int failures;
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
    static Thread start(Runnable r) { Thread t = new Thread(r); t.start(); return t; }
    static long time(int n, Runnable r) throws InterruptedException {
        CountDownLatch go = new CountDownLatch(1); List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < n; i++) ts.add(start(() -> { try { go.await(); } catch (InterruptedException ignored) { } r.run(); }));
        long t0 = System.nanoTime(); go.countDown(); for (Thread t : ts) t.join(); return (System.nanoTime() - t0) / 1_000_000;
    }
}

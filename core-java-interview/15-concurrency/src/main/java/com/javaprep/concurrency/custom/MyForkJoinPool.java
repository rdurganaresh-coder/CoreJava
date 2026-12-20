package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;

/**
 * MyForkJoinPool — a work-stealing pool from scratch:
 *   • every worker owns a deque: it pushes/pops at the HEAD (LIFO: cache-hot, depth-first)
 *   • idle workers STEAL from the TAIL of a random victim (FIFO: the oldest = biggest chunk of work)
 *   • external submissions go to a shared queue
 *   • join() never just blocks inside a worker: it HELPS — if the task is still in our own deque we run it
 *     ourselves ("tryUnpush"), otherwise we run other tasks until it is done. This is why fork/join recursion
 *     can't starve itself, while the same recursion on a fixed thread pool with blocking get() deadlocks.
 * Run: java MyForkJoinPool.java
 */
public class MyForkJoinPool {

    final Worker[] workers;
    final ConcurrentLinkedQueue<MyTask<?>> submissions = new ConcurrentLinkedQueue<>();
    final AtomicLong steals = new AtomicLong(), helpedJoins = new AtomicLong();
    volatile boolean shutdown;

    MyForkJoinPool(int parallelism) {
        workers = new Worker[parallelism];
        for (int i = 0; i < parallelism; i++) { workers[i] = new Worker(i); }
        for (Worker w : workers) w.start();
    }

    final class Worker extends Thread {
        final ConcurrentLinkedDeque<MyTask<?>> deque = new ConcurrentLinkedDeque<>();
        final int index;
        Worker(int i) { super("my-fj-worker-" + i); this.index = i; setDaemon(true); }
        MyForkJoinPool pool() { return MyForkJoinPool.this; }
        @Override public void run() {
            int idle = 0;
            while (!shutdown) {
                MyTask<?> t = findWork(this);
                if (t != null) { t.exec(); idle = 0; }
                else if (++idle > 64) LockSupport.parkNanos(50_000);          // nothing to do: back off
                else Thread.onSpinWait();
            }
        }
    }

    /** Own deque (LIFO) → steal from others (FIFO end) → shared submission queue. */
    MyTask<?> findWork(Worker w) {
        MyTask<?> t = w.deque.pollFirst();
        if (t != null) return t;
        int n = workers.length, start = ThreadLocalRandom.current().nextInt(n);
        for (int k = 0; k < n; k++) {
            Worker victim = workers[(start + k) % n];
            if (victim != w && (t = victim.deque.pollLast()) != null) { steals.incrementAndGet(); return t; }
        }
        return submissions.poll();
    }

    <V> V invoke(MyTask<V> task) { submissions.add(task); return task.join(); }

    void shutdown() { shutdown = true; }

    // ================================================================ the task type (RecursiveTask equivalent)
    abstract static class MyTask<V> {
        private static final int PENDING = 0, NORMAL = 1, EXCEPTIONAL = 2;
        private final AtomicInteger status = new AtomicInteger(PENDING);
        private volatile V result;
        private volatile Throwable error;
        private final AtomicBoolean claimed = new AtomicBoolean();           // a task runs exactly once

        protected abstract V compute();

        final void exec() {
            if (!claimed.compareAndSet(false, true)) return;
            try { result = compute(); status.set(NORMAL); }
            catch (Throwable t) { error = t; status.set(EXCEPTIONAL); }
            synchronized (this) { notifyAll(); }                             // wake external joiners
        }
        final boolean isDone() { return status.get() != PENDING; }

        /** fork(): push onto the CURRENT worker's deque (or the shared queue if called from outside). */
        final MyTask<V> fork() {
            if (Thread.currentThread() instanceof MyForkJoinPool.Worker w) w.deque.addFirst(this);
            else throw new IllegalStateException("fork() outside the pool: use pool.invoke()");
            return this;
        }

        final V join() {
            Thread cur = Thread.currentThread();
            if (cur instanceof MyForkJoinPool.Worker w) {
                MyForkJoinPool pool = w.pool();
                if (!isDone() && w.deque.peekFirst() == this && w.deque.removeFirstOccurrence(this)) exec();   // tryUnpush: not stolen → run it here
                while (!isDone()) {                                          // stolen → HELP instead of blocking
                    MyTask<?> other = pool.findWork(w);
                    if (other != null) { pool.helpedJoins.incrementAndGet(); other.exec(); }
                    else Thread.onSpinWait();
                }
            } else {
                synchronized (this) { while (!isDone()) { try { wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new CancellationException(); } } }
            }
            if (status.get() == EXCEPTIONAL) throw new RuntimeException(error);
            return result;
        }
    }

    // ================================================================ demo tasks
    static final class SumTask extends MyTask<Long> {
        final long[] a; final int lo, hi;
        SumTask(long[] a, int lo, int hi) { this.a = a; this.lo = lo; this.hi = hi; }
        @Override protected Long compute() {
            if (hi - lo <= 20_000) { long s = 0; for (int i = lo; i < hi; i++) s += a[i]; return s; }
            int mid = (lo + hi) >>> 1;
            SumTask left = new SumTask(a, lo, mid);
            left.fork();
            long right = new SumTask(a, mid, hi).compute();
            return left.join() + right;
        }
    }
    static final class Fib extends MyTask<Long> {
        final int n;
        Fib(int n) { this.n = n; }
        @Override protected Long compute() {
            if (n <= 15) return seqFib(n);
            Fib f1 = new Fib(n - 1);
            f1.fork();
            return new Fib(n - 2).compute() + f1.join();
        }
    }
    static long seqFib(int n) { return n < 2 ? n : seqFib(n - 1) + seqFib(n - 2); }

    public static void main(String[] args) throws Exception {
        int par = Math.max(2, Runtime.getRuntime().availableProcessors());
        MyForkJoinPool pool = new MyForkJoinPool(par);

        long[] data = new long[5_000_000];
        for (int i = 0; i < data.length; i++) data[i] = i + 1;
        long expected = 5_000_000L * 5_000_001L / 2;
        long t0 = System.nanoTime();
        long sum = pool.invoke(new SumTask(data, 0, data.length));
        System.out.printf("parallel sum 1..5M = %d %s (%d ms, parallelism %d)%n", sum, sum == expected ? "✔" : "✘", (System.nanoTime() - t0) / 1_000_000, par);

        t0 = System.nanoTime();
        long fib = pool.invoke(new Fib(32));
        System.out.printf("fib(32) = %d %s (%d ms)  — tens of thousands of forked tasks%n", fib, fib == seqFib(32) ? "✔" : "✘", (System.nanoTime() - t0) / 1_000_000);
        System.out.printf("steals = %,d, joins that HELPED by running other tasks = %,d%n", pool.steals.get(), pool.helpedJoins.get());
        pool.shutdown();

        System.out.println("── Same recursion on a FIXED pool with blocking Future.get() ──");
        ExecutorService fixed = Executors.newFixedThreadPool(par);
        Future<Long> f = fixed.submit(() -> blockingFib(fixed, 20));
        try { f.get(2, TimeUnit.SECONDS); System.out.println("finished (unexpected)"); }
        catch (TimeoutException e) { System.out.println("still waiting after 2 s → thread-starvation DEADLOCK: every worker blocks in get() on queued subtasks ✔ (fork/join's helping avoids this)"); }
        fixed.shutdownNow();
        if (sum != expected || fib != seqFib(32)) throw new AssertionError();
    }

    static long blockingFib(ExecutorService ex, int n) throws Exception {
        if (n < 2) return n;
        Future<Long> a = ex.submit(() -> blockingFib(ex, n - 1));
        return blockingFib(ex, n - 2) + a.get();                   // blocks a pool thread
    }
}

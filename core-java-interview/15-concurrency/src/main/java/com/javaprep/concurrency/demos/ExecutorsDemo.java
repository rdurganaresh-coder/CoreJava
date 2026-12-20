package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * ExecutorService (every method), Executors factories, the ThreadPoolExecutor submission algorithm
 * (core → queue → max → reject), rejection policies, hooks, monitoring getters, exceptions in
 * execute vs submit, graceful shutdown.
 * Run: java ExecutorsDemo.java
 */
public class ExecutorsDemo {
    static void p(String label, Object value) { System.out.printf("%-54s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== submit / invokeAll / invokeAny =====");
        try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
            Future<Integer> f = pool.submit(() -> 6 * 7);
            p("submit(Callable).get()", f.get());
            Future<String> fr = pool.submit(() -> { }, "fixed-result");
            p("submit(Runnable, result).get()", fr.get());
            List<Callable<String>> tasks = List.of(() -> slow("A", 300), () -> slow("B", 100), () -> slow("C", 200));
            List<String> all = new ArrayList<>();
            for (Future<String> x : pool.invokeAll(tasks)) all.add(x.get());
            p("invokeAll (waits for all, keeps order)", all);
            p("invokeAny (first successful)", pool.invokeAny(tasks));
            List<Future<String>> timed = pool.invokeAll(tasks, 150, TimeUnit.MILLISECONDS);
            StringBuilder sb = new StringBuilder();
            for (Future<String> x : timed) sb.append(x.isCancelled() ? "cancelled " : x.get() + " ");
            p("invokeAll(timeout 150ms)", sb);
            p("Future.state() / resultNow() (Java 19)", f.state() + " / " + f.resultNow());
        }

        System.out.println("\n===== Exceptions: execute() vs submit() =====");
        ExecutorService ex = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "worker");
            t.setUncaughtExceptionHandler((th, e) -> p("  execute(): uncaught handler got", e.getMessage()));
            return t;
        });
        ex.execute(() -> { throw new RuntimeException("from execute"); });
        Future<?> hidden = ex.submit(() -> { throw new RuntimeException("from submit"); });
        Thread.sleep(200);
        p("  submit(): nothing printed until get()", "");
        try { hidden.get(); } catch (ExecutionException e) { p("  get() → ExecutionException cause", e.getCause().getMessage()); }
        shutdownAndAwait(ex);

        System.out.println("\n===== ThreadPoolExecutor: core=2, max=4, queue=2 → submit 8 slow tasks =====");
        AtomicInteger rejected = new AtomicInteger();
        ThreadPoolExecutor tpe = new ThreadPoolExecutor(2, 4, 1, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(2), namedFactory("tpe"), (r, e) -> rejected.incrementAndGet());
        CountDownLatch release = new CountDownLatch(1);
        for (int i = 1; i <= 8; i++) {
            tpe.execute(() -> await(release));
            p("after task " + i + ": poolSize / queue / rejected", tpe.getPoolSize() + " / " + tpe.getQueue().size() + " / " + rejected.get());
        }
        System.out.println("   → tasks 1-2 start core threads, 3-4 queue, 5-6 add non-core threads, 7-8 are rejected");
        release.countDown();
        Thread.sleep(200);
        p("getCompletedTaskCount / getLargestPoolSize", tpe.getCompletedTaskCount() + " / " + tpe.getLargestPoolSize());
        Thread.sleep(1_500);
        p("after keepAlive (1s): poolSize shrinks back to core", tpe.getPoolSize());
        tpe.allowCoreThreadTimeOut(true);
        Thread.sleep(1_500);
        p("allowCoreThreadTimeOut(true) → poolSize", tpe.getPoolSize());
        p("prestartAllCoreThreads() started", tpe.prestartAllCoreThreads() + " → poolSize " + tpe.getPoolSize());
        tpe.shutdown();

        System.out.println("\n===== Unbounded queue: max pool size is NEVER used =====");
        ThreadPoolExecutor fixedLike = new ThreadPoolExecutor(2, 50, 1, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        CountDownLatch rel2 = new CountDownLatch(1);
        for (int i = 0; i < 100; i++) fixedLike.execute(() -> await(rel2));
        p("100 tasks, core=2, max=50, unbounded queue → poolSize", fixedLike.getPoolSize() + ", queued " + fixedLike.getQueue().size());
        rel2.countDown(); fixedLike.shutdown();

        System.out.println("\n===== Rejection policies (core=1, max=1, queue=1, 3 tasks) =====");
        for (RejectedExecutionHandler h : List.of(new ThreadPoolExecutor.AbortPolicy(), new ThreadPoolExecutor.CallerRunsPolicy(),
                new ThreadPoolExecutor.DiscardPolicy(), new ThreadPoolExecutor.DiscardOldestPolicy())) {
            p(h.getClass().getSimpleName(), rejectionOutcome(h));
        }

        System.out.println("\n===== Hooks: beforeExecute / afterExecute / terminated =====");
        ThreadPoolExecutor hooked = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>()) {
            @Override protected void beforeExecute(Thread t, Runnable r) { System.out.println("   beforeExecute on " + t.getName()); }
            @Override protected void afterExecute(Runnable r, Throwable t) {
                Throwable err = t;
                if (err == null && r instanceof Future<?> fut && fut.isDone()) {
                    try { fut.get(); } catch (ExecutionException e) { err = e.getCause(); } catch (Exception ignored) { }
                }
                System.out.println("   afterExecute, error = " + err);
            }
            @Override protected void terminated() { System.out.println("   terminated()"); }
        };
        hooked.submit(() -> System.out.println("   task body"));
        hooked.submit(() -> { throw new IllegalStateException("surfaced by afterExecute"); });
        shutdownAndAwait(hooked);

        System.out.println("\n===== shutdown() vs shutdownNow() =====");
        ExecutorService s1 = Executors.newSingleThreadExecutor();
        for (int i = 0; i < 5; i++) s1.submit(() -> sleep(100));
        s1.shutdown();
        try { s1.submit(() -> { }); } catch (RejectedExecutionException e) { p("submit after shutdown()", "RejectedExecutionException"); }
        p("awaitTermination(2s) (queued tasks still run)", s1.awaitTermination(2, TimeUnit.SECONDS));
        ExecutorService s2 = Executors.newSingleThreadExecutor();
        for (int i = 0; i < 5; i++) s2.submit(() -> sleep(1_000));
        Thread.sleep(50);
        p("shutdownNow() → never-started tasks returned", s2.shutdownNow().size());
        p("isShutdown / awaitTermination(1s)", s2.isShutdown() + " / " + s2.awaitTermination(1, TimeUnit.SECONDS));

        System.out.println("\n===== Executors factories =====");
        describe("newFixedThreadPool(3)", Executors.newFixedThreadPool(3));
        describe("newCachedThreadPool()", Executors.newCachedThreadPool());
        describe("newSingleThreadExecutor()", Executors.newSingleThreadExecutor());
        describe("newScheduledThreadPool(2)", Executors.newScheduledThreadPool(2));
        describe("newWorkStealingPool()", Executors.newWorkStealingPool());
        describe("newVirtualThreadPerTaskExecutor()", Executors.newVirtualThreadPerTaskExecutor());
    }

    static void describe(String name, ExecutorService e) {
        String d = e.getClass().getSimpleName();
        if (e instanceof ThreadPoolExecutor t) d += " core=" + t.getCorePoolSize() + " max=" + (t.getMaximumPoolSize() == Integer.MAX_VALUE ? "MAX_INT" : t.getMaximumPoolSize()) + " queue=" + t.getQueue().getClass().getSimpleName();
        if (e instanceof ForkJoinPool f) d += " parallelism=" + f.getParallelism();
        p(name, d);
        e.shutdown();
    }

    static String rejectionOutcome(RejectedExecutionHandler h) throws InterruptedException {
        ThreadPoolExecutor t = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), h);
        CountDownLatch release = new CountDownLatch(1);
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        String outcome = "";
        try {
            t.execute(() -> { await(release); ran.add("task1"); });
            t.execute(() -> ran.add("task2(queued)"));
            t.execute(() -> ran.add("task3 on " + Thread.currentThread().getName()));
        } catch (RejectedExecutionException e) { outcome = "threw RejectedExecutionException; "; }
        release.countDown();
        t.shutdown(); t.awaitTermination(1, TimeUnit.SECONDS);
        return outcome + "ran " + ran;
    }

    static ThreadFactory namedFactory(String prefix) {
        AtomicInteger n = new AtomicInteger();
        return r -> new Thread(r, prefix + "-" + n.incrementAndGet());
    }

    static void shutdownAndAwait(ExecutorService pool) throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(5, TimeUnit.SECONDS)) pool.shutdownNow();
    }

    static String slow(String s, long ms) { sleep(ms); return s; }
    static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}

package com.javaprep.concurrency.questions100;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 100-Java-Concurrency-questions (Artem Prigoda): the bounded blocking queue and the "poor man's"
 * thread pool, with the original JUnit tests turned into checks plus checks for each fixed bug.
 * Cache sizes and false sharing are in {@link CacheAndFalseSharing}.
 */
public class Questions100Demo {

    static final String TEXT = "His fool's heart was persuaded, and he took his bow from its case. "
            + "This bow was made from the horns of a wild ibex which he had killed as it was bounding from a rock";

    static void fill(BlockingQueue<Long> q, int n) { for (long i = 0; i < n; i++) q.add(i); }

    /** Runs {@code n} copies of {@code task} on a pool and waits for them. */
    static void runConcurrently(int n, Runnable task) throws InterruptedException {
        try (ExecutorService ex = Executors.newFixedThreadPool(Math.max(2, Runtime.getRuntime().availableProcessors()))) {
            for (int i = 0; i < n; i++) ex.submit(task);
        }                                                              // close() waits for all tasks (Java 19+)
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. BoundedBlockingQueue: the original tests");
        BoundedBlockingQueue<Long> q = new BoundedBlockingQueue<>(10);
        AtomicInteger ok = new AtomicInteger(), fail = new AtomicInteger();
        runConcurrently(11, () -> { try { q.add(1L); ok.incrementAndGet(); } catch (IllegalStateException e) { fail.incrementAndGet(); } });
        Check.eq("11 concurrent add(): 10 succeed, 1 throws 'Queue is full'", ok.get() + "/" + fail.get() + " size " + q.size(), "10/1 size 10");
        q.clear(); ok.set(0); fail.set(0);
        runConcurrently(11, () -> { if (q.offer(1L)) ok.incrementAndGet(); else fail.incrementAndGet(); });
        Check.eq("11 concurrent offer(): 10 true, 1 false", ok.get() + "/" + fail.get(), "10/1");
        ok.set(0); fail.set(0);
        runConcurrently(11, () -> { try { q.remove(); ok.incrementAndGet(); } catch (RuntimeException e) { fail.incrementAndGet(); } });
        Check.eq("11 concurrent remove() on 10: 10 succeed, 1 throws", ok.get() + "/" + fail.get() + " size " + q.size(), "10/1 size 0");
        fill(q, 10); ok.set(0); fail.set(0);
        runConcurrently(11, () -> { if (q.poll() != null) ok.incrementAndGet(); else fail.incrementAndGet(); });
        Check.eq("11 concurrent poll() on 10: 10 values, 1 null", ok.get() + "/" + fail.get(), "10/1");
        fill(q, 10);
        Check.eq("offer(x, 10 ms) on a full queue → false", q.offer(99L, 10, TimeUnit.MILLISECONDS), false);
        q.clear();
        Check.eq("poll(10 ms) on an empty queue → null", q.poll(10, TimeUnit.MILLISECONDS), null);

        int n = 10_000;
        List<Long> taken = Collections.synchronizedList(new ArrayList<>());
        try (ExecutorService takers = Executors.newFixedThreadPool(2); ExecutorService putters = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < n; i++) takers.submit(() -> { taken.add(q.take()); return null; });
            for (long i = 0; i < n; i++) { final long v = i; putters.submit(() -> { q.put(v); return null; }); }
        }
        Check.eq("10,000 put() vs 10,000 take(): all delivered, queue empty", taken.size() + " / " + q.size(), "10000 / 0");

        Check.section("2. BoundedBlockingQueue: the fixed bugs");
        BoundedBlockingQueue<String> one = new BoundedBlockingQueue<>(1);
        one.put("A");
        List<Boolean> result = new ArrayList<>();
        long[] waitedMs = new long[1];
        Thread offerer = new Thread(() -> {
            long t0 = System.nanoTime();
            try { result.add(one.offer("B", 400, TimeUnit.MILLISECONDS)); } catch (InterruptedException ignored) { }
            waitedMs[0] = (System.nanoTime() - t0) / 1_000_000;
        });
        offerer.start();
        while (offerer.getState() != Thread.State.TIMED_WAITING) Thread.sleep(1);
        synchronized (one) {                                           // remove + refill atomically: a wake-up with no space
            one.remove();
            one.add("C");
        }
        offerer.join();
        Check.eq("timed offer woken while still full keeps waiting, then false", result, List.of(false));
        Check.eq("…and waited the full timeout (original returned at once)", waitedMs[0] >= 350, true);
        BoundedBlockingQueue<Integer> ten = new BoundedBlockingQueue<>(10);
        List<Integer> twenty = new ArrayList<>();
        for (int i = 0; i < 20; i++) twenty.add(i);
        Check.throwsEx("addAll of 20 into a capacity-10 queue (original accepted all 20)", IllegalStateException.class, () -> ten.addAll(twenty));
        Check.eq("…and stopped at the limit", ten.size() + " / remaining " + ten.remainingCapacity(), "10 / remaining 0");
        Check.throwsEx("offer(null)", NullPointerException.class, () -> ten.offer(null));
        List<Integer> drained = new ArrayList<>();
        Check.eq("drainTo(list, 3)", ten.drainTo(drained, 3) + " → " + drained, "3 → [0, 1, 2]");
        Check.throwsEx("drainTo(itself)", IllegalArgumentException.class, () -> ten.drainTo(ten));
        Check.eq("iterator is a snapshot (no CME while modifying)", snapshotIsSafe(ten), true);

        Check.section("3. PoorManThreadExecutor: the original tests");
        String[] words = TEXT.split("\\W+");
        int expected = Arrays.stream(words).mapToInt(String::length).sum();
        PoorManThreadExecutor pool = new PoorManThreadExecutor(4);
        int total = 0;
        for (String w : words) total += pool.submit(w::length).get();
        Check.eq("sum of word lengths via submit(Callable).get()", total, expected);
        AtomicInteger executed = new AtomicInteger();
        for (String w : words) pool.execute(executed::incrementAndGet);
        pool.shutdown();
        Check.eq("shutdown() then awaitTermination(1 s)", pool.awaitTermination(1, TimeUnit.SECONDS), true);
        Check.eq("every queued task ran before the workers stopped", executed.get(), words.length);
        Check.eq("isShutdown / isTerminated", pool.isShutdown() + "/" + pool.isTerminated(), "true/true");

        PoorManThreadExecutor pool2 = new PoorManThreadExecutor(4);
        List<Future<Void>> futures = new ArrayList<>();
        for (String w : words) futures.add(pool2.submit(() -> { if (w.length() % 2 == 0) throw new IllegalStateException("Even"); }));
        long thrown = 0;
        for (Future<Void> f : futures) try { f.get(); } catch (java.util.concurrent.ExecutionException e) { thrown++; }
        Check.eq("exceptions are kept in each Future (ExecutionException)", thrown, Arrays.stream(words).filter(w -> w.length() % 2 == 0).count());
        Check.eq("not shut down by default", pool2.isShutdown(), false);
        pool2.shutdown();
        pool2.awaitTermination(1, TimeUnit.SECONDS);

        Check.section("4. PoorManThreadExecutor: the fixed bugs");
        PoorManThreadExecutor idle = new PoorManThreadExecutor(3);
        Thread.sleep(50);                                              // let all workers block in take()
        idle.shutdown();
        Check.eq("shutdown() wakes IDLE workers (original: hung forever)", idle.awaitTermination(1, TimeUnit.SECONDS), true);
        Check.throwsEx("execute() after shutdown is rejected (original accepted it)", RejectedExecutionException.class, () -> { idle.execute(() -> { }); return null; });

        PoorManThreadExecutor sturdy = new PoorManThreadExecutor(2);
        CountDownLatch errorsDone = new CountDownLatch(5);
        for (int i = 0; i < 5; i++) sturdy.execute(() -> { errorsDone.countDown(); throw new AssertionError("an Error, not an Exception"); });
        errorsDone.await();
        Check.eq("5 tasks threw Errors: both workers still alive (original: pool died)", sturdy.submit(() -> "still working").get() + ", live " + sturdy.liveWorkers(), "still working, live 2");
        Check.eq("failures counted", sturdy.failures(), 5);
        CountDownLatch block = new CountDownLatch(1);
        sturdy.execute(() -> { try { block.await(); } catch (InterruptedException ignored) { } });
        sturdy.execute(() -> { try { block.await(); } catch (InterruptedException ignored) { } });
        for (int i = 0; i < 3; i++) sturdy.execute(() -> { });
        Thread.sleep(50);
        Check.eq("shutdownNow() returns the 3 tasks that never started", sturdy.shutdownNow().size(), 3);
        Check.eq("…and interrupts the running ones", sturdy.awaitTermination(1, TimeUnit.SECONDS), true);
        Check.summary();
    }

    static boolean snapshotIsSafe(BoundedBlockingQueue<Integer> q) {
        for (Integer ignored : q) q.poll();
        return true;
    }
}

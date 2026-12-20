package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * CountDownLatch (start gun + completion), CyclicBarrier (barrier action, reuse, broken barrier),
 * Semaphore (concurrency limit, no ownership, fairness), Phaser (dynamic parties, phases, onAdvance),
 * Exchanger (double buffering).
 * Run: java SynchronizersDemo.java
 */
public class SynchronizersDemo {
    static void p(String label, Object value) { System.out.printf("%-52s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== CountDownLatch: start gun + wait for completion =====");
        int workers = 4;
        CountDownLatch startGun = new CountDownLatch(1), finished = new CountDownLatch(workers);
        long[] startTimes = new long[workers];
        for (int i = 0; i < workers; i++) {
            final int id = i;
            new Thread(() -> {
                try { startGun.await(); startTimes[id] = System.nanoTime(); Thread.sleep(50 + id * 20); }
                catch (InterruptedException ignored) { }
                finally { finished.countDown(); }
            }).start();
        }
        Thread.sleep(100);
        p("workers waiting, getCount() of finished", finished.getCount());
        startGun.countDown();
        p("finished.await(1s)", finished.await(1, TimeUnit.SECONDS) + ", getCount=" + finished.getCount());
        long spread = (Arrays.stream(startTimes).max().getAsLong() - Arrays.stream(startTimes).min().getAsLong()) / 1_000;
        p("all workers started within", spread + " µs of each other");
        finished.countDown();
        p("countDown() at 0 does nothing → getCount", finished.getCount());

        System.out.println("\n===== CyclicBarrier: 3 parties, 3 rounds, barrier action =====");
        AtomicInteger round = new AtomicInteger();
        CyclicBarrier barrier = new CyclicBarrier(3, () -> System.out.println("   ── barrier action: round " + round.incrementAndGet() + " complete (run by " + Thread.currentThread().getName() + ")"));
        Thread[] parties = new Thread[3];
        for (int i = 0; i < 3; i++) {
            parties[i] = new Thread(() -> {
                try { for (int r = 0; r < 3; r++) { Thread.sleep(ThreadLocalRandom.current().nextInt(50)); barrier.await(); } }
                catch (Exception e) { System.out.println(e); }
            }, "party-" + i);
            parties[i].start();
        }
        for (Thread t : parties) t.join();
        p("barrier reused across rounds; isBroken()", barrier.isBroken());

        System.out.println("\n===== CyclicBarrier: a timeout breaks the barrier for everyone =====");
        CyclicBarrier fragile = new CyclicBarrier(3);
        List<String> outcomes = Collections.synchronizedList(new ArrayList<>());
        Thread a = new Thread(() -> outcomes.add("A: " + awaitOutcome(fragile, 200)));
        Thread b = new Thread(() -> outcomes.add("B: " + awaitOutcome(fragile, 5_000)));
        a.start(); b.start(); a.join(); b.join();                 // the 3rd party never arrives
        p("outcomes", outcomes);
        p("isBroken() → reset()", fragile.isBroken() + " → " + resetAndCheck(fragile));

        System.out.println("\n===== Semaphore: limit concurrency to 3 of 10 tasks =====");
        Semaphore permits = new Semaphore(3);
        AtomicInteger inside = new AtomicInteger(), maxInside = new AtomicInteger();
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) pool.submit(() -> {
                permits.acquireUninterruptibly();
                try { maxInside.accumulateAndGet(inside.incrementAndGet(), Math::max); sleep(100); inside.decrementAndGet(); }
                finally { permits.release(); }
            });
        }
        p("max tasks inside at once", maxInside.get() + " ✔");
        p("tryAcquire(5) with 3 permits", permits.tryAcquire(5) + ", availablePermits=" + permits.availablePermits());
        permits.release();                                        // release WITHOUT acquiring!
        p("release() without acquire → availablePermits", permits.availablePermits() + "  ← no ownership, count can grow");
        p("drainPermits()", permits.drainPermits() + " → available " + permits.availablePermits());
        p("tryAcquire(100ms) on empty semaphore", permits.tryAcquire(100, TimeUnit.MILLISECONDS));

        System.out.println("\n===== Phaser: dynamic parties, 3 phases =====");
        Phaser phaser = new Phaser(1) {
            @Override protected boolean onAdvance(int phase, int parties) {
                System.out.println("   ── onAdvance: phase " + phase + " done, registered parties = " + parties);
                return phase >= 2 || parties == 0;                // terminate after phase 2
            }
        };
        for (int i = 0; i < 3; i++) {
            phaser.register();
            final int id = i;
            new Thread(() -> {
                while (!phaser.isTerminated()) {
                    sleep(20 * (id + 1));
                    if (id == 2 && phaser.getPhase() == 1) { phaser.arriveAndDeregister(); return; }   // leaves after phase 0
                    phaser.arriveAndAwaitAdvance();
                }
            }).start();
        }
        while (!phaser.isTerminated()) phaser.arriveAndAwaitAdvance();
        p("phaser terminated at phase (negative = terminated)", phaser.getPhase());

        System.out.println("\n===== Exchanger: double buffering =====");
        Exchanger<List<Integer>> exchanger = new Exchanger<>();
        AtomicLong consumedSum = new AtomicLong();
        Thread producer = new Thread(() -> {
            List<Integer> buf = new ArrayList<>();
            try {
                for (int i = 1; i <= 100; i++) { buf.add(i); if (buf.size() == 10) buf = exchanger.exchange(buf); }   // hand full, get empty
            } catch (InterruptedException ignored) { }
        });
        Thread consumer = new Thread(() -> {
            List<Integer> buf = new ArrayList<>();
            try {
                for (int k = 0; k < 10; k++) { buf = exchanger.exchange(buf); buf.forEach(consumedSum::addAndGet); buf.clear(); }
            } catch (InterruptedException ignored) { }
        });
        producer.start(); consumer.start(); producer.join(); consumer.join();
        p("sum of 1..100 via 10 buffer swaps", consumedSum.get() + (consumedSum.get() == 5050 ? " ✔" : " ✘"));
    }

    static String awaitOutcome(CyclicBarrier b, long ms) {
        try { b.await(ms, TimeUnit.MILLISECONDS); return "passed"; }
        catch (TimeoutException e) { return "TimeoutException"; }
        catch (BrokenBarrierException e) { return "BrokenBarrierException"; }
        catch (InterruptedException e) { return "interrupted"; }
    }
    static String resetAndCheck(CyclicBarrier b) { b.reset(); return "isBroken=" + b.isBroken(); }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}

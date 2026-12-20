package com.javaprep.concurrency.demos;

import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/**
 * Creates REAL deadlocks (synchronized and ReentrantLock), detects them with ThreadMXBean exactly like
 * jstack does, then shows two fixes: global lock ordering and tryLock-with-timeout + back-off.
 * The deadlocked threads are daemons, so the JVM still exits.
 * Run: java DeadlockDemo.java
 */
public class DeadlockDemo {
    static void p(String label, Object value) { System.out.printf("%-50s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== 1. Deadlock with synchronized =====");
        Object a = new Object(), b = new Object();
        CyclicBarrier bothHoldFirst = new CyclicBarrier(2);
        startDaemon("T1", () -> { synchronized (a) { await(bothHoldFirst); synchronized (b) { } } });
        startDaemon("T2", () -> { synchronized (b) { await(bothHoldFirst); synchronized (a) { } } });
        Thread.sleep(300);
        report();

        System.out.println("\n===== 2. Deadlock with ReentrantLock (ownable synchronizers) =====");
        ReentrantLock l1 = new ReentrantLock(), l2 = new ReentrantLock();
        CyclicBarrier both2 = new CyclicBarrier(2);
        startDaemon("T3", () -> { l1.lock(); await(both2); l2.lock(); });
        startDaemon("T4", () -> { l2.lock(); await(both2); l1.lock(); });
        Thread.sleep(300);
        report();

        System.out.println("\n===== 3. Fix A: global lock ordering (bank transfers) =====");
        Account[] accts = {new Account(1, 1_000), new Account(2, 1_000), new Account(3, 1_000)};
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            for (int i = 0; i < 6; i++) {
                final int seed = i;
                pool.submit(() -> {
                    Random r = new Random(seed);
                    for (int k = 0; k < 50_000; k++) {
                        Account from = accts[r.nextInt(3)], to = accts[r.nextInt(3)];
                        if (from != to) transferOrdered(from, to, 1);
                    }
                });
            }
        }
        long total = Arrays.stream(accts).mapToLong(x -> x.balance).sum();
        p("300k random transfers finished; total balance", total + (total == 3_000 ? " ✔ conserved, no deadlock" : " ✘"));

        System.out.println("\n===== 4. Fix B: tryLock with timeout + randomized back-off =====");
        ReentrantLock x = new ReentrantLock(), y = new ReentrantLock();
        int[] doneCount = {0};
        Thread t5 = new Thread(() -> { for (int i = 0; i < 1_000; i++) lockBoth(x, y, doneCount); });
        Thread t6 = new Thread(() -> { for (int i = 0; i < 1_000; i++) lockBoth(y, x, doneCount); });   // opposite order!
        t5.start(); t6.start(); t5.join(); t6.join();
        p("2 threads × 1000 opposite-order acquisitions", doneCount[0] + " completed ✔ (no deadlock)");
    }

    static void report() {
        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        long[] ids = mx.findDeadlockedThreads();          // monitors AND ownable synchronizers
        if (ids == null) { p("findDeadlockedThreads()", "none"); return; }
        p("findDeadlockedThreads() found", ids.length + " threads");
        for (ThreadInfo info : mx.getThreadInfo(ids, true, true)) {
            System.out.printf("   \"%s\" %s waiting for %s held by \"%s\"%n", info.getThreadName(), info.getThreadState(), info.getLockName(), info.getLockOwnerName());
        }
    }

    static class Account { final int id; long balance; Account(int id, long b) { this.id = id; balance = b; } }

    static void transferOrdered(Account from, Account to, long amt) {
        Account first = from.id < to.id ? from : to, second = first == from ? to : from;
        synchronized (first) { synchronized (second) { from.balance -= amt; to.balance += amt; } }
    }

    static void lockBoth(ReentrantLock first, ReentrantLock second, int[] done) {
        while (true) {
            try {
                if (first.tryLock(10, TimeUnit.MILLISECONDS)) {
                    try {
                        if (second.tryLock(10, TimeUnit.MILLISECONDS)) {
                            try { synchronized (done) { done[0]++; } return; } finally { second.unlock(); }
                        }
                    } finally { first.unlock(); }
                }
                Thread.sleep(ThreadLocalRandom.current().nextInt(3));     // jitter avoids livelock
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    static void startDaemon(String name, Runnable r) { Thread t = new Thread(r, name); t.setDaemon(true); t.start(); }
    static void await(CyclicBarrier b) { try { b.await(); } catch (Exception e) { throw new RuntimeException(e); } }
}

package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Dining Philosophers (LeetCode 1226): 5 philosophers, 5 forks, each needs both neighbours' forks.
 *   naive        : everyone takes LEFT then RIGHT  → can deadlock (circular wait)
 *   ordering     : always take the LOWER-numbered fork first → breaks circular wait
 *   butler       : Semaphore(4): at most 4 may try to eat → a cycle of 5 is impossible
 *   tryLock      : take left, tryLock right with timeout, else put left down and retry (breaks hold-and-wait)
 */
public class DiningPhilosophers {
    interface Strategy { void eat(int p, ReentrantLock[] forks, Runnable meal) throws InterruptedException; }

    static final Strategy NAIVE = (p, f, meal) -> {
        ReentrantLock left = f[p], right = f[(p + 1) % f.length];
        left.lock(); try { Thread.sleep(1); right.lock(); try { meal.run(); } finally { right.unlock(); } } finally { left.unlock(); }
    };
    static final Strategy ORDERING = (p, f, meal) -> {
        int a = p, b = (p + 1) % f.length;
        ReentrantLock first = f[Math.min(a, b)], second = f[Math.max(a, b)];
        first.lock(); try { second.lock(); try { meal.run(); } finally { second.unlock(); } } finally { first.unlock(); }
    };
    static final Semaphore BUTLER = new Semaphore(4);
    static final Strategy BUTLER_STRATEGY = (p, f, meal) -> {
        BUTLER.acquire();
        try { NAIVE.eat(p, f, meal); } finally { BUTLER.release(); }
    };
    static final Strategy TRY_LOCK = (p, f, meal) -> {
        ReentrantLock left = f[p], right = f[(p + 1) % f.length];
        while (true) {
            left.lock();
            try {
                if (right.tryLock(1, TimeUnit.MILLISECONDS)) { try { meal.run(); return; } finally { right.unlock(); } }
            } finally { left.unlock(); }
            Thread.sleep(ThreadLocalRandom.current().nextInt(2));          // random back-off prevents livelock
        }
    };

    /** Returns meals eaten, or -1 if the table deadlocked (no progress within the timeout). */
    static long dine(Strategy s, int meals) throws InterruptedException {
        int n = 5;
        ReentrantLock[] forks = new ReentrantLock[n];
        for (int i = 0; i < n; i++) forks[i] = new ReentrantLock();
        AtomicLong eaten = new AtomicLong();
        CountDownLatch done = new CountDownLatch(n);
        for (int p = 0; p < n; p++) {
            final int id = p;
            Thread t = new Thread(() -> { try { for (int m = 0; m < meals; m++) s.eat(id, forks, eaten::incrementAndGet); } catch (InterruptedException ignored) { } finally { done.countDown(); } });
            t.setDaemon(true);                                                // deadlocked philosophers must not keep the JVM alive
            t.start();
        }
        return done.await(5, TimeUnit.SECONDS) ? eaten.get() : -1;
    }

    public static void main(String[] args) throws Exception {
        System.out.println("naive (left then right):   " + result(dine(NAIVE, 200), 1_000));
        System.out.println("global fork ordering:      " + result(dine(ORDERING, 200), 1_000));
        System.out.println("butler Semaphore(4):       " + result(dine(BUTLER_STRATEGY, 200), 1_000));
        System.out.println("tryLock + back-off:        " + result(dine(TRY_LOCK, 200), 1_000));
    }
    static String result(long eaten, long expected) { return eaten < 0 ? "DEADLOCK (no progress in 5 s) ✘  ← circular wait" : eaten + " meals ✔"; }
}
